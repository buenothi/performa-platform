package br.com.performacloud.platform.core.painel.internal.aplicacao;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.clientes.SituacaoDaEmpresa;
import br.com.performacloud.platform.core.contatos.Contatos;
import br.com.performacloud.platform.core.contratos.Contratos;
import br.com.performacloud.platform.core.contratos.ResumoDoContrato;
import br.com.performacloud.platform.core.painel.internal.dominio.HistoricoDeEstagios;
import br.com.performacloud.platform.core.painel.internal.dominio.IndicadoresDoCiclo;
import br.com.performacloud.platform.core.painel.internal.dominio.Prazos;
import br.com.performacloud.platform.core.painel.PainelDoTime;
import br.com.performacloud.platform.core.painel.internal.dominio.SituacaoNoCiclo;

/**
 * Monta o painel do time a partir das APIs públicas de Clientes, Contatos e Contratos e da projeção das mudanças de
 * estágio. Aba Hoje: {@link #montar()}; aba Números: {@link #numeros(int, boolean)}.
 */
@Service
@Transactional(readOnly = true)
public class PainelService implements PainelDoTime {

    /** Teto de empresas lidas para o painel; acima disso o painel precisa de uma consulta própria. */
    static final int LIMITE = 1000;

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    private final Empresas empresas;
    private final Contatos contatos;
    private final Contratos contratos;
    private final HistoricoDeEstagios historico;
    private final Clock clock;

    PainelService(Empresas empresas, Contatos contatos, Contratos contratos, HistoricoDeEstagios historico, Clock clock) {
        this.empresas = empresas;
        this.contatos = contatos;
        this.contratos = contratos;
        this.historico = historico;
        this.clock = clock;
    }

    /** Aba Hoje: empresas no ciclo com o próximo passo, e o contrato que está andando. */
    public Painel montar() {
        Instant agora = clock.instant();
        List<SituacaoDaEmpresa> todas = empresas.situacoes(LIMITE);
        List<ResumoDoContrato> resumos = contratos.resumosParaOPainel();

        Map<String, Long> porEstagio = new TreeMap<>();
        todas.forEach(e -> porEstagio.merge(e.estagio(), 1L, Long::sum));

        // Contrato mostrado na linha: o que espera aceite; se não houver, o assinado que espera a vigência.
        Map<UUID, ResumoDoContrato> contratoDaEmpresa = new HashMap<>();
        resumos.stream().filter(c -> "ASSINADO".equals(c.status()))
                .forEach(c -> contratoDaEmpresa.put(c.empresaId(), c));
        resumos.stream().filter(c -> "AGUARDANDO_ASSINATURA".equals(c.status()))
                .forEach(c -> contratoDaEmpresa.put(c.empresaId(), c));

        List<EmpresaNoPainel> noCiclo = avaliarNoCiclo(todas, agora).stream()
                .map(p -> new EmpresaNoPainel(p.empresa(), p.situacao(), contratoDaEmpresa.get(p.empresa().id())))
                // Quem está parado há mais tempo primeiro; empate, mais pendências primeiro.
                .sorted(Comparator.comparingLong((EmpresaNoPainel p) -> p.situacao().diasParada()).reversed()
                        .thenComparing(p -> -p.situacao().pendencias().size()))
                .toList();

        Map<SituacaoNoCiclo.ComQuem, Long> porResponsavel = new EnumMap<>(SituacaoNoCiclo.ComQuem.class);
        noCiclo.forEach(p -> porResponsavel.merge(p.situacao().comQuem(), 1L, Long::sum));
        return new Painel(agora, porEstagio, porResponsavel, noCiclo);
    }

    /**
     * Aba Números: o ciclo de vida nos últimos {@code dias} dias.
     *
     * @param comFinanceiro inclui a receita (só quem tem {@code painel:financeiro})
     */
    public Numeros numeros(int dias, boolean comFinanceiro) {
        Instant agora = clock.instant();
        Instant inicio = agora.minus(Duration.ofDays(dias));
        List<SituacaoDaEmpresa> todas = empresas.situacoes(LIMITE);

        Map<String, Long> porEstagio = new TreeMap<>();
        todas.forEach(e -> porEstagio.merge(e.estagio(), 1L, Long::sum));

        List<EmpresaNoPainel> noCiclo = avaliarNoCiclo(todas, agora);
        Map<String, Long> pendencias = new TreeMap<>();
        noCiclo.forEach(p -> p.situacao().pendencias().forEach(id -> pendencias.merge(id, 1L, Long::sum)));
        long semResponsavel = noCiclo.stream().filter(p -> p.empresa().responsavelId() == null).count();
        long paradas = noCiclo.stream().filter(p -> p.situacao().diasParada() >= Prazos.DIAS_PARADA).count();

        IndicadoresDoCiclo ciclo = IndicadoresDoCiclo.calcular(historico.todas(), inicio, agora);

        List<ResumoDoContrato> resumos = contratos.resumosParaOPainel();
        LocalDate hoje = LocalDate.ofInstant(agora, BRASILIA);
        Instant limiteAceite = agora.minus(Duration.ofDays(Prazos.DIAS_SEM_ACEITE));
        ContratosEmNumeros emContratos = new ContratosEmNumeros(
                contar(resumos, c -> "AGUARDANDO_ASSINATURA".equals(c.status())),
                contar(resumos, c -> "AGUARDANDO_ASSINATURA".equals(c.status()) && !c.desde().isAfter(limiteAceite)),
                contar(resumos, c -> "ASSINADO".equals(c.status())
                        && (c.vigenciaInicio() == null || c.vigenciaInicio().isAfter(hoje))),
                contar(resumos, c -> "ATIVO".equals(c.status())));

        Receita receita = null;
        if (comFinanceiro) {
            Predicate<ResumoDoContrato> ativadoNoPeriodo = c -> "ATIVO".equals(c.status()) && c.ativadoEm() != null
                    && !c.ativadoEm().isBefore(inicio);
            receita = new Receita(
                    somar(resumos, c -> "ATIVO".equals(c.status()), ResumoDoContrato::valorMensal),
                    somar(resumos, ativadoNoPeriodo, ResumoDoContrato::valorMensal),
                    somar(resumos, ativadoNoPeriodo, ResumoDoContrato::valorImplantacao),
                    somar(resumos, c -> "ASSINADO".equals(c.status()), ResumoDoContrato::valorMensal));
        }
        return new Numeros(agora, dias, porEstagio, ciclo, pendencias, noCiclo.size(), semResponsavel, paradas,
                emContratos, receita);
    }

    @Override
    public List<EmpresaNoCiclo> empresasNoCiclo() {
        return montar().empresas().stream()
                .map(p -> new EmpresaNoCiclo(p.empresa().id(),
                        p.empresa().nomeFantasia() == null || p.empresa().nomeFantasia().isBlank()
                                ? p.empresa().razaoSocial() : p.empresa().nomeFantasia(),
                        p.empresa().estagio(), p.situacao().comQuem().name(), p.situacao().proximoPasso().name(),
                        p.situacao().diasParada(), p.empresa().atualizadoEm()))
                .toList();
    }

    /** Empresas de Lead a Onboarding com a situação no ciclo (sem o contrato, que só a aba Hoje mostra). */
    private List<EmpresaNoPainel> avaliarNoCiclo(List<SituacaoDaEmpresa> todas, Instant agora) {
        Map<UUID, Set<String>> papeis = contatos.papeisPorEmpresa();
        Map<UUID, Set<String>> emAndamento = contratos.emAndamentoPorEmpresa();
        return todas.stream()
                .filter(e -> SituacaoNoCiclo.NO_CICLO.contains(e.estagio()))
                .map(e -> new EmpresaNoPainel(e, SituacaoNoCiclo.avaliar(e.estagio(), e.qtdUsuarios(), e.sedeConfirmada(),
                        papeis.getOrDefault(e.id(), Set.of()), emAndamento.getOrDefault(e.id(), Set.of()),
                        e.atualizadoEm(), agora), null))
                .toList();
    }

    private static long contar(List<ResumoDoContrato> resumos, Predicate<ResumoDoContrato> filtro) {
        return resumos.stream().filter(filtro).count();
    }

    private static BigDecimal somar(List<ResumoDoContrato> resumos, Predicate<ResumoDoContrato> filtro,
                                    Function<ResumoDoContrato, BigDecimal> valor) {
        return resumos.stream().filter(filtro).map(valor).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    public record Painel(Instant geradoEm, Map<String, Long> porEstagio,
                         Map<SituacaoNoCiclo.ComQuem, Long> porResponsavel, List<EmpresaNoPainel> empresas) {
    }

    /** @param contrato o contrato aguardando aceite ou, se não houver, o assinado aguardando a vigência */
    public record EmpresaNoPainel(SituacaoDaEmpresa empresa, SituacaoNoCiclo situacao, ResumoDoContrato contrato) {
    }

    public record Numeros(Instant geradoEm, int dias, Map<String, Long> porEstagio, IndicadoresDoCiclo ciclo,
                          Map<String, Long> pendencias, long noCiclo, long semResponsavel, long paradas,
                          ContratosEmNumeros contratos, Receita receita) {
    }

    /**
     * @param aguardandoAceite      enviados e ainda sem aceite
     * @param semAceiteHaMaisDe     desses, os enviados há {@link Prazos#DIAS_SEM_ACEITE} dias ou mais
     * @param aguardandoVigencia    assinados com a vigência ainda por começar
     * @param ativos                em vigor
     */
    public record ContratosEmNumeros(long aguardandoAceite, long semAceiteHaMaisDe, long aguardandoVigencia,
                                     long ativos) {
    }

    /**
     * @param mensalContratada  soma mensal dos contratos ativos
     * @param mensalNova        parte dela que entrou no período (contratos ativados nele)
     * @param implantacao       implantação dos contratos ativados no período
     * @param mensalAAtivar     soma mensal dos contratos assinados que ainda não começaram
     */
    public record Receita(BigDecimal mensalContratada, BigDecimal mensalNova, BigDecimal implantacao,
                          BigDecimal mensalAAtivar) {
    }
}
