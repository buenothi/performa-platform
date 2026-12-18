package br.com.performacloud.platform.core.financeiro.internal.aplicacao;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.financeiro.internal.dominio.Balancete;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Balanco;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CalendarioDeFaturamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Cobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CobrancaRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Conta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Despesa;
import br.com.performacloud.platform.core.financeiro.internal.dominio.DespesaRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Dinheiro;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Dre;
import br.com.performacloud.platform.core.financeiro.internal.dominio.FluxoDeCaixa;
import br.com.performacloud.platform.core.financeiro.internal.dominio.LancamentoRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Movimento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Natureza;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PlanoDeContas;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Razao;
import br.com.performacloud.platform.core.financeiro.internal.dominio.RegraContabilException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaDespesa;
import br.com.performacloud.platform.core.financeiro.internal.dominio.TipoDeConta;

/** Livros e demonstrações, sempre calculados a partir dos lançamentos (nada é guardado à parte). */
@Service
@Transactional(readOnly = true)
public class RelatorioService {

    /** Até cinco anos por relatório, para a consulta não pesar. */
    private static final int MAXIMO_DIAS = 366 * 5;

    private final LancamentoRepositorio lancamentos;
    private final PlanoDeContasService planoService;
    private final CobrancaRepositorio cobrancas;
    private final DespesaRepositorio despesas;
    private final Clock clock;

    RelatorioService(LancamentoRepositorio lancamentos, PlanoDeContasService planoService,
                     CobrancaRepositorio cobrancas, DespesaRepositorio despesas, Clock clock) {
        this.lancamentos = lancamentos;
        this.planoService = planoService;
        this.cobrancas = cobrancas;
        this.despesas = despesas;
        this.clock = clock;
    }

    /** Livro-caixa: entradas e saídas de caixa e bancos (todas as disponibilidades ou uma delas). */
    public Razao livroCaixa(LocalDate de, LocalDate ate, UUID contaId) {
        periodo(de, ate);
        PlanoDeContas plano = planoService.plano();
        Set<UUID> contas;
        if (contaId == null) {
            contas = disponibilidades(plano);
        } else {
            Conta c = plano.exigir(contaId);
            if (!c.disponibilidade()) {
                throw new RegraContabilException("O livro-caixa é de caixa e bancos; para outra conta, use o razão");
            }
            contas = analiticasSob(plano, c);
        }
        return Razao.montar(plano, contas, Natureza.DEVEDORA, lancamentos.queTocam(contas, de, ate),
                saldoDevedorAntes(contas, de), de, ate);
    }

    /** Razão de uma conta (sintética soma as analíticas abaixo). */
    public Razao razao(UUID contaId, LocalDate de, LocalDate ate) {
        periodo(de, ate);
        PlanoDeContas plano = planoService.plano();
        Conta conta = plano.exigir(contaId);
        Set<UUID> contas = analiticasSob(plano, conta);
        return Razao.montar(plano, contas, conta.natureza(), lancamentos.queTocam(contas, de, ate),
                saldoDevedorAntes(contas, de), de, ate);
    }

    public Balancete balancete(LocalDate de, LocalDate ate, boolean comZeradas) {
        periodo(de, ate);
        return Balancete.montar(planoService.plano(), lancamentos.movimentos(null, de.minusDays(1)),
                lancamentos.movimentos(de, ate), de, ate, comZeradas);
    }

    public Balanco balanco(LocalDate ate, boolean comZeradas) {
        return Balanco.montar(planoService.plano(), lancamentos.movimentos(null, ate), ate, comZeradas);
    }

    public Dre dre(LocalDate de, LocalDate ate) {
        periodo(de, ate);
        // O encerramento do exercício zera as contas de resultado: a DRE mostra o resultado de antes dele.
        return Dre.montar(planoService.plano(), lancamentos.movimentosSemEncerramento(de, ate), de, ate);
    }

    public FluxoDeCaixa fluxoDeCaixa(LocalDate de, LocalDate ate) {
        periodo(de, ate);
        PlanoDeContas plano = planoService.plano();
        Set<UUID> contas = disponibilidades(plano);
        BigDecimal inicial = saldoDevedorAntes(contas, de);
        return FluxoDeCaixa.montar(plano, contas, lancamentos.queTocam(contas, de, ate), inicial, de, ate);
    }

    /** Saldo de cada conta (na natureza dela) até a data, com as sintéticas somando as filhas. */
    public Map<UUID, BigDecimal> saldos(LocalDate ate) {
        PlanoDeContas plano = planoService.plano();
        Balancete b = Balancete.montar(plano, Map.of(), lancamentos.movimentos(null, ate), ate, ate, true);
        return b.linhas().stream().collect(Collectors.toMap(Balancete.Linha::contaId, Balancete.Linha::saldoAtual));
    }

    /**
     * Números da visão geral.
     *
     * @param saldoDisponivel caixa e bancos hoje
     * @param resultadoDoMes  receitas menos custos e despesas do mês corrente (competência)
     */
    public record Resumo(BigDecimal saldoDisponivel, BigDecimal aReceber, BigDecimal vencido, int clientesInadimplentes,
                         BigDecimal aPagar, BigDecimal aPagarVencido, BigDecimal receitaDoMes, BigDecimal despesasDoMes,
                         BigDecimal resultadoDoMes, BigDecimal recebidoNoMes, BigDecimal pagoNoMes) {
    }

    public Resumo resumo() {
        LocalDate hoje = CalendarioDeFaturamento.hoje(clock);
        LocalDate inicioMes = hoje.withDayOfMonth(1);
        LocalDate fimMes = hoje.withDayOfMonth(hoje.lengthOfMonth());
        PlanoDeContas plano = planoService.plano();
        Set<UUID> disp = disponibilidades(plano);
        BigDecimal saldo = saldoDevedorAntes(disp, hoje.plusDays(1));

        List<Cobranca> abertas = cobrancas.emAberto();
        BigDecimal aReceber = abertas.stream().map(Cobranca::saldo).reduce(Dinheiro.ZERO, BigDecimal::add);
        List<Cobranca> vencidas = abertas.stream().filter(c -> c.diasDeAtraso(hoje) > 0).toList();
        BigDecimal vencido = vencidas.stream().map(Cobranca::saldo).reduce(Dinheiro.ZERO, BigDecimal::add);
        int inadimplentes = (int) vencidas.stream().map(Cobranca::empresaId).distinct().count();

        List<Despesa> pendentes = despesas.listar(new DespesaRepositorio.Filtro(StatusDaDespesa.PENDENTE, null, null,
                10_000));
        BigDecimal aPagar = pendentes.stream().map(Despesa::valor).reduce(Dinheiro.ZERO, BigDecimal::add);
        BigDecimal aPagarVencido = pendentes.stream().filter(d -> d.vencimento().isBefore(hoje)).map(Despesa::valor)
                .reduce(Dinheiro.ZERO, BigDecimal::add);

        Map<UUID, Movimento> doMes = lancamentos.movimentosSemEncerramento(inicioMes, fimMes);
        BigDecimal receitas = Dinheiro.ZERO;
        BigDecimal custos = Dinheiro.ZERO;
        for (Conta c : plano.contas()) {
            Movimento m = doMes.get(c.id());
            if (m == null || c.tipo() != TipoDeConta.ANALITICA) {
                continue;
            }
            switch (c.grupo()) {
                case RECEITA -> receitas = receitas.add(m.creditos().subtract(m.debitos()));
                case DESPESA -> custos = custos.add(m.debitos().subtract(m.creditos()));
                default -> {
                }
            }
        }
        FluxoDeCaixa fluxo = FluxoDeCaixa.montar(plano, disp, lancamentos.queTocam(disp, inicioMes, hoje), saldo,
                inicioMes, hoje);
        BigDecimal entradas = fluxo.atividades().stream().map(FluxoDeCaixa.Atividade::totalEntradas)
                .reduce(Dinheiro.ZERO, BigDecimal::add);
        BigDecimal saidas = fluxo.atividades().stream().map(FluxoDeCaixa.Atividade::totalSaidas)
                .reduce(Dinheiro.ZERO, BigDecimal::add);
        return new Resumo(saldo, aReceber, vencido, inadimplentes, aPagar, aPagarVencido, receitas, custos,
                receitas.subtract(custos), entradas, saidas);
    }

    private BigDecimal saldoDevedorAntes(Set<UUID> contas, LocalDate data) {
        Map<UUID, Movimento> antes = lancamentos.movimentos(null, data.minusDays(1));
        return contas.stream().map(id -> antes.getOrDefault(id, Movimento.NENHUM).liquidoDevedor())
                .reduce(Dinheiro.ZERO, BigDecimal::add);
    }

    private static Set<UUID> disponibilidades(PlanoDeContas plano) {
        return plano.contas().stream().filter(c -> c.disponibilidade() && c.tipo() == TipoDeConta.ANALITICA)
                .map(Conta::id).collect(Collectors.toSet());
    }

    private static Set<UUID> analiticasSob(PlanoDeContas plano, Conta raiz) {
        if (raiz.tipo() == TipoDeConta.ANALITICA) {
            return Set.of(raiz.id());
        }
        return plano.contas().stream().filter(c -> c.tipo() == TipoDeConta.ANALITICA)
                .filter(c -> plano.linhagem(c.id()).stream().anyMatch(a -> a.id().equals(raiz.id())))
                .map(Conta::id).collect(Collectors.toSet());
    }

    private static void periodo(LocalDate de, LocalDate ate) {
        if (de == null || ate == null) {
            throw new IllegalArgumentException("Informe o período (de e até)");
        }
        if (ate.isBefore(de)) {
            throw new IllegalArgumentException("O fim do período é anterior ao início");
        }
        if (java.time.temporal.ChronoUnit.DAYS.between(de, ate) > MAXIMO_DIAS) {
            throw new IllegalArgumentException("Período longo demais (máximo de 5 anos)");
        }
    }
}
