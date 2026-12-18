package br.com.performacloud.platform.core.financeiro.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Lançamentos, estornos e as demonstrações montadas a partir deles. */
class EscrituracaoTest {

    private static final Instant AGORA = Instant.parse("2026-12-17T12:00:00Z");
    private static final LocalDate D1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate D31 = LocalDate.of(2026, 12, 31);

    // Plano mínimo: banco, clientes, imobilizado, depreciação (redutora), fornecedores, empréstimo, capital, receita,
    // juros recebidos, despesa e custo.
    private final Conta ativo = raiz("1", GrupoContabil.ATIVO);
    private final Conta passivo = raiz("2", GrupoContabil.PASSIVO);
    private final Conta receitas = raiz("3", GrupoContabil.RECEITA);
    private final Conta despesas = raiz("4", GrupoContabil.DESPESA);
    private final Conta banco = conta("1.1", ativo, GrupoContabil.ATIVO, Natureza.DEVEDORA, true, null, null);
    private final Conta clientes = conta("1.2", ativo, GrupoContabil.ATIVO, Natureza.DEVEDORA, false, null, null);
    private final Conta imobilizado = conta("1.3", ativo, GrupoContabil.ATIVO, Natureza.DEVEDORA, false, null,
            AtividadeDoFluxo.INVESTIMENTO);
    private final Conta depreciacao = conta("1.4", ativo, GrupoContabil.ATIVO, Natureza.CREDORA, false, null,
            AtividadeDoFluxo.INVESTIMENTO);
    private final Conta fornecedores = conta("2.1", passivo, GrupoContabil.PASSIVO, Natureza.CREDORA, false, null, null);
    private final Conta emprestimo = conta("2.2", passivo, GrupoContabil.PASSIVO, Natureza.CREDORA, false, null,
            AtividadeDoFluxo.FINANCIAMENTO);
    private final Conta capital = conta("2.3", passivo, GrupoContabil.PATRIMONIO_LIQUIDO, Natureza.CREDORA, false, null,
            AtividadeDoFluxo.FINANCIAMENTO);
    private final Conta receita = conta("3.1", receitas, GrupoContabil.RECEITA, Natureza.CREDORA, false,
            ClasseDre.RECEITA_BRUTA, null);
    private final Conta juros = conta("3.2", receitas, GrupoContabil.RECEITA, Natureza.CREDORA, false,
            ClasseDre.RECEITA_FINANCEIRA, null);
    private final Conta custo = conta("4.1", despesas, GrupoContabil.DESPESA, Natureza.DEVEDORA, false, ClasseDre.CUSTO,
            null);
    private final Conta deprecDespesa = conta("4.2", despesas, GrupoContabil.DESPESA, Natureza.DEVEDORA, false, null,
            null);
    private final PlanoDeContas plano = new PlanoDeContas(List.of(ativo, passivo, receitas, despesas, banco, clientes,
            imobilizado, depreciacao, fornecedores, emprestimo, capital, receita, juros, custo, deprecDespesa));

    @Test
    void lancamentoPrecisaFecharEEstornoInverte() {
        assertThatThrownBy(() -> lanc(D1, Partida.debito(banco.id(), v(10)), Partida.credito(capital.id(), v(9))))
                .isInstanceOf(RegraContabilException.class);
        assertThatThrownBy(() -> lanc(D1, Partida.debito(banco.id(), v(10)), Partida.debito(capital.id(), v(10))))
                .isInstanceOf(RegraContabilException.class);
        assertThatThrownBy(() -> Partida.debito(banco.id(), new BigDecimal("0.001")))
                .isInstanceOf(IllegalArgumentException.class);

        Lancamento l = comNumero(lanc(D1, Partida.debito(banco.id(), v(100)), Partida.credito(capital.id(), v(60)),
                Partida.credito(emprestimo.id(), v(40))), 7);
        Lancamento e = l.estorno(UUID.randomUUID(), D31, "valor errado", "ana", AGORA);
        assertThat(e.origem()).isEqualTo(OrigemDoLancamento.ESTORNO);
        assertThat(e.estornoDe()).isEqualTo(l.id());
        assertThat(e.historico()).isEqualTo("Estorno do lançamento nº 7 - valor errado");
        assertThat(e.partidas()).extracting(Partida::lado).containsExactly(Lado.C, Lado.D, Lado.D);
        assertThatThrownBy(() -> l.estorno(UUID.randomUUID(), D1.minusDays(1), null, "ana", AGORA))
                .isInstanceOf(RegraContabilException.class);
    }

    @Test
    void demonstracoesFecham() {
        List<Lancamento> livro = List.of(
                // Capital de 10.000 e empréstimo de 5.000 entram no banco.
                comNumero(lanc(D1, Partida.debito(banco.id(), v(15000)), Partida.credito(capital.id(), v(10000)),
                        Partida.credito(emprestimo.id(), v(5000))), 1),
                // Compra de computador 3.000 à vista.
                comNumero(lanc(LocalDate.of(2026, 12, 2), Partida.debito(imobilizado.id(), v(3000)),
                        Partida.credito(banco.id(), v(3000))), 2),
                // Faturou 2.000 (competência) e recebeu 2.020 com juros.
                comNumero(lanc(LocalDate.of(2026, 12, 3), Partida.debito(clientes.id(), v(2000)),
                        Partida.credito(receita.id(), v(2000))), 3),
                comNumero(lanc(LocalDate.of(2026, 12, 10), Partida.debito(banco.id(), v(2020)),
                        Partida.credito(clientes.id(), v(2000)), Partida.credito(juros.id(), v(20))), 4),
                // Custo de 500 a prazo e depreciação de 50.
                comNumero(lanc(LocalDate.of(2026, 12, 15), Partida.debito(custo.id(), v(500)),
                        Partida.credito(fornecedores.id(), v(500))), 5),
                comNumero(lanc(LocalDate.of(2026, 12, 31), Partida.debito(deprecDespesa.id(), v(50)),
                        Partida.credito(depreciacao.id(), v(50))), 6));
        Map<UUID, Movimento> mov = movimentos(livro);

        Balancete balancete = Balancete.montar(plano, Map.of(), mov, D1, D31, false);
        assertThat(balancete.fechado()).isTrue();
        assertThat(balancete.totalDebitos()).isEqualByComparingTo("22570");
        assertThat(linha(balancete, "1").saldoAtual()).isEqualByComparingTo("16970"); // banco 14020 + computador 3000 - 50 de depreciação
        assertThat(linha(balancete, "1.4").saldoAtual()).isEqualByComparingTo("50"); // redutora, na natureza credora

        Balanco balanco = Balanco.montar(plano, mov, D31, false);
        assertThat(balanco.fechado()).isTrue();
        assertThat(balanco.totalAtivo()).isEqualByComparingTo("16970");
        assertThat(balanco.resultadoDoPeriodo()).isEqualByComparingTo("1470");
        assertThat(balanco.totalPassivo()).isEqualByComparingTo("5500");
        assertThat(balanco.totalPatrimonioLiquido()).isEqualByComparingTo("11470");
        assertThat(balanco.ativo()).filteredOn(l -> l.codigo().equals("1.4")).first()
                .extracting(Balanco.Linha::valor).satisfies(x -> assertThat((BigDecimal) x).isEqualByComparingTo("-50"));

        Dre dre = Dre.montar(plano, mov, D1, D31);
        assertThat(dre.receitaLiquida()).isEqualByComparingTo("2000");
        assertThat(dre.lucroBruto()).isEqualByComparingTo("1500");
        assertThat(dre.resultadoOperacional()).isEqualByComparingTo("1450");
        assertThat(dre.resultadoLiquido()).isEqualByComparingTo("1470");

        Razao caixa = Razao.montar(plano, Set.of(banco.id()), Natureza.DEVEDORA,
                livro.stream().filter(l -> l.partidas().stream().anyMatch(p -> p.contaId().equals(banco.id()))).toList(),
                v(0), D1, D31);
        assertThat(caixa.linhas()).hasSize(3);
        assertThat(caixa.linhas().get(1).saida()).isEqualByComparingTo("3000");
        assertThat(caixa.linhas().get(1).contrapartida()).isEqualTo("1.3 - 1.3");
        assertThat(caixa.saldoFinal()).isEqualByComparingTo("14020");

        FluxoDeCaixa fluxo = FluxoDeCaixa.montar(plano, Set.of(banco.id()), livro, v(0), D1, D31);
        assertThat(fluxo.saldoFinal()).isEqualByComparingTo("14020");
        assertThat(atividade(fluxo, AtividadeDoFluxo.OPERACIONAL).liquido()).isEqualByComparingTo("2020");
        assertThat(atividade(fluxo, AtividadeDoFluxo.INVESTIMENTO).liquido()).isEqualByComparingTo("-3000");
        assertThat(atividade(fluxo, AtividadeDoFluxo.FINANCIAMENTO).liquido()).isEqualByComparingTo("15000");
        assertThat(fluxo.meses()).hasSize(1);
    }

    @Test
    void contaNovaSegueAHierarquia() {
        Conta.Dados dados = new Conta.Dados("Banco Inter", null, false, null, null, null);
        Conta nova = Conta.nova(UUID.randomUUID(), ativo, "1.9", TipoDeConta.ANALITICA, dados, "ana", AGORA);
        assertThat(nova.grupo()).isEqualTo(GrupoContabil.ATIVO);
        assertThat(nova.natureza()).isEqualTo(Natureza.DEVEDORA);
        assertThat(Conta.nova(UUID.randomUUID(), banco.contaPaiId() == null ? ativo : ativo, "1.10",
                TipoDeConta.SINTETICA, dados, "ana", AGORA).nivel()).isEqualTo(2);
        assertThatThrownBy(() -> Conta.nova(UUID.randomUUID(), ativo, "2.9", TipoDeConta.ANALITICA, dados, "ana", AGORA))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Conta.nova(UUID.randomUUID(), banco, "1.1.1", TipoDeConta.ANALITICA, dados, "ana",
                AGORA)).isInstanceOf(RegraContabilException.class);
        assertThatThrownBy(() -> Conta.nova(UUID.randomUUID(), passivo, "2.9", TipoDeConta.ANALITICA,
                new Conta.Dados("x", null, true, null, null, null), "ana", AGORA))
                .isInstanceOf(RegraContabilException.class);
        assertThat(PlanoDeContas.ORDEM_DO_CODIGO.compare("1.10", "1.9")).isPositive();
        assertThat(plano.classeDre(deprecDespesa.id())).isEqualTo(ClasseDre.DESPESA_OPERACIONAL);
    }

    // ---------------------------------------------------------------- apoio

    private static Conta raiz(String codigo, GrupoContabil grupo) {
        return new Conta(UUID.randomUUID(), codigo, codigo, grupo, TipoDeConta.SINTETICA, grupo.natureza(), null, null,
                false, null, null, null, true, AGORA, AGORA, "x", 0);
    }

    private static Conta conta(String codigo, Conta pai, GrupoContabil grupo, Natureza natureza, boolean disp,
                               ClasseDre dre, AtividadeDoFluxo fluxo) {
        return new Conta(UUID.randomUUID(), codigo, codigo, grupo, TipoDeConta.ANALITICA, natureza, pai.id(), null,
                disp, dre, fluxo, null, true, AGORA, AGORA, "x", 0);
    }

    private static Lancamento lanc(LocalDate data, Partida... partidas) {
        return Lancamento.novo(UUID.randomUUID(), data, "teste", null, OrigemDoLancamento.MANUAL, null, null,
                List.of(partidas), "ana", AGORA);
    }

    private static Lancamento comNumero(Lancamento l, long n) {
        return new Lancamento(l.id(), n, l.data(), l.historico(), l.documento(), l.origem(), l.origemId(),
                l.estornoDe(), l.estornadoPor(), l.partidas(), l.criadoEm(), l.criadoPor());
    }

    private static Map<UUID, Movimento> movimentos(List<Lancamento> livro) {
        Map<UUID, Movimento> m = new java.util.HashMap<>();
        for (Lancamento l : livro) {
            for (Partida p : l.partidas()) {
                Movimento mov = p.lado() == Lado.D ? new Movimento(p.valor(), Dinheiro.ZERO)
                        : new Movimento(Dinheiro.ZERO, p.valor());
                m.merge(p.contaId(), mov, Movimento::mais);
            }
        }
        return m;
    }

    private static Balancete.Linha linha(Balancete b, String codigo) {
        return b.linhas().stream().filter(l -> l.codigo().equals(codigo)).findFirst().orElseThrow();
    }

    private static FluxoDeCaixa.Atividade atividade(FluxoDeCaixa f, AtividadeDoFluxo a) {
        return f.atividades().stream().filter(x -> x.atividade() == a).findFirst().orElseThrow();
    }

    private static BigDecimal v(double valor) {
        return BigDecimal.valueOf(valor).setScale(2);
    }
}
