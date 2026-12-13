package br.com.performacloud.platform.core.painel.internal.aplicacao;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.clientes.SituacaoDaEmpresa;
import br.com.performacloud.platform.core.contatos.Contatos;
import br.com.performacloud.platform.core.contratos.Contratos;
import br.com.performacloud.platform.core.painel.PainelDoTime;
import br.com.performacloud.platform.core.painel.internal.dominio.SituacaoNoCiclo;

/** Monta o painel do time a partir das APIs públicas de Clientes, Contatos e Contratos. */
@Service
@Transactional(readOnly = true)
public class PainelService implements PainelDoTime {

    /** Teto de empresas lidas para o painel; acima disso o painel precisa de uma consulta própria. */
    static final int LIMITE = 1000;

    private final Empresas empresas;
    private final Contatos contatos;
    private final Contratos contratos;
    private final Clock clock;

    PainelService(Empresas empresas, Contatos contatos, Contratos contratos, Clock clock) {
        this.empresas = empresas;
        this.contatos = contatos;
        this.contratos = contratos;
        this.clock = clock;
    }

    public Painel montar() {
        Instant agora = clock.instant();
        List<SituacaoDaEmpresa> todas = empresas.situacoes(LIMITE);
        Map<UUID, Set<String>> papeis = contatos.papeisPorEmpresa();
        Map<UUID, Set<String>> emAndamento = contratos.emAndamentoPorEmpresa();

        Map<String, Long> porEstagio = new TreeMap<>();
        todas.forEach(e -> porEstagio.merge(e.estagio(), 1L, Long::sum));

        List<EmpresaNoPainel> noCiclo = todas.stream()
                .filter(e -> SituacaoNoCiclo.NO_CICLO.contains(e.estagio()))
                .map(e -> new EmpresaNoPainel(e, SituacaoNoCiclo.avaliar(e.estagio(), e.qtdUsuarios(), e.sedeConfirmada(),
                        papeis.getOrDefault(e.id(), Set.of()), emAndamento.getOrDefault(e.id(), Set.of()),
                        e.atualizadoEm(), agora)))
                // Quem está parado há mais tempo primeiro; empate, mais pendências primeiro.
                .sorted(Comparator.comparingLong((EmpresaNoPainel p) -> p.situacao().diasParada()).reversed()
                        .thenComparing(p -> -p.situacao().pendencias().size()))
                .toList();

        Map<SituacaoNoCiclo.ComQuem, Long> porResponsavel = new EnumMap<>(SituacaoNoCiclo.ComQuem.class);
        noCiclo.forEach(p -> porResponsavel.merge(p.situacao().comQuem(), 1L, Long::sum));
        return new Painel(agora, porEstagio, porResponsavel, noCiclo);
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

    public record Painel(Instant geradoEm, Map<String, Long> porEstagio,
                         Map<SituacaoNoCiclo.ComQuem, Long> porResponsavel, List<EmpresaNoPainel> empresas) {
    }

    public record EmpresaNoPainel(SituacaoDaEmpresa empresa, SituacaoNoCiclo situacao) {
    }
}
