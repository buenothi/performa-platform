package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Demonstração dos Fluxos de Caixa pelo método direto (NBC TG 03): o dinheiro que entrou e saiu das disponibilidades
 * no período, separado por atividade (operacional, investimento, financiamento) pela conta de contrapartida, e o
 * resumo de cada mês. Num lançamento com várias contrapartidas, cada uma leva a parte dela.
 */
public record FluxoDeCaixa(LocalDate de, LocalDate ate, BigDecimal saldoInicial, List<Atividade> atividades,
                           BigDecimal variacao, BigDecimal saldoFinal, List<Mes> meses) {

    public record Atividade(AtividadeDoFluxo atividade, String rotulo, List<Item> entradas, List<Item> saidas,
                            BigDecimal totalEntradas, BigDecimal totalSaidas, BigDecimal liquido) {
    }

    public record Item(UUID contaId, String codigo, String nome, BigDecimal valor) {
    }

    public record Mes(String mes, BigDecimal entradas, BigDecimal saidas, BigDecimal saldoFinal) {
    }

    public static FluxoDeCaixa montar(PlanoDeContas plano, Set<UUID> disponibilidades, List<Lancamento> lancamentos,
                                      BigDecimal saldoInicial, LocalDate de, LocalDate ate) {
        Map<AtividadeDoFluxo, Map<UUID, BigDecimal>> entradas = new EnumMap<>(AtividadeDoFluxo.class);
        Map<AtividadeDoFluxo, Map<UUID, BigDecimal>> saidas = new EnumMap<>(AtividadeDoFluxo.class);
        for (AtividadeDoFluxo a : AtividadeDoFluxo.values()) {
            entradas.put(a, new TreeMap<>());
            saidas.put(a, new TreeMap<>());
        }
        Map<YearMonth, BigDecimal[]> porMes = new TreeMap<>();
        for (YearMonth m = YearMonth.from(de); !m.isAfter(YearMonth.from(ate)); m = m.plusMonths(1)) {
            porMes.put(m, new BigDecimal[] {Dinheiro.ZERO, Dinheiro.ZERO});
        }
        for (Lancamento l : lancamentos) {
            BigDecimal caixa = l.partidas().stream().filter(p -> disponibilidades.contains(p.contaId()))
                    .map(Partida::comSinal).reduce(Dinheiro.ZERO, BigDecimal::add);
            if (caixa.signum() == 0) {
                continue;
            }
            for (Partida p : l.partidas()) {
                if (disponibilidades.contains(p.contaId())) {
                    continue;
                }
                // Crédito na contrapartida = dinheiro entrando; débito = saindo.
                BigDecimal efeito = p.comSinal().negate();
                AtividadeDoFluxo atividade = plano.atividade(p.contaId());
                if (efeito.signum() > 0) {
                    entradas.get(atividade).merge(p.contaId(), efeito, BigDecimal::add);
                } else {
                    saidas.get(atividade).merge(p.contaId(), efeito.negate(), BigDecimal::add);
                }
            }
            BigDecimal[] mes = porMes.computeIfAbsent(YearMonth.from(l.data()),
                    k -> new BigDecimal[] {Dinheiro.ZERO, Dinheiro.ZERO});
            if (caixa.signum() > 0) {
                mes[0] = mes[0].add(caixa);
            } else {
                mes[1] = mes[1].add(caixa.negate());
            }
        }
        List<Atividade> atividades = new ArrayList<>();
        BigDecimal variacao = Dinheiro.ZERO;
        for (AtividadeDoFluxo a : AtividadeDoFluxo.values()) {
            List<Item> e = itens(plano, entradas.get(a));
            List<Item> s = itens(plano, saidas.get(a));
            BigDecimal te = e.stream().map(Item::valor).reduce(Dinheiro.ZERO, BigDecimal::add);
            BigDecimal ts = s.stream().map(Item::valor).reduce(Dinheiro.ZERO, BigDecimal::add);
            atividades.add(new Atividade(a, a.rotulo(), e, s, te, ts, te.subtract(ts)));
            variacao = variacao.add(te).subtract(ts);
        }
        List<Mes> meses = new ArrayList<>();
        BigDecimal saldo = saldoInicial;
        for (var m : porMes.entrySet()) {
            saldo = saldo.add(m.getValue()[0]).subtract(m.getValue()[1]);
            meses.add(new Mes(m.getKey().toString(), m.getValue()[0], m.getValue()[1], saldo));
        }
        return new FluxoDeCaixa(de, ate, saldoInicial, atividades, variacao, saldoInicial.add(variacao), meses);
    }

    private static List<Item> itens(PlanoDeContas plano, Map<UUID, BigDecimal> valores) {
        List<Item> itens = new ArrayList<>();
        for (Conta c : plano.contas()) {
            BigDecimal v = valores.get(c.id());
            if (v != null && v.signum() != 0) {
                itens.add(new Item(c.id(), c.codigo(), c.nome(), v));
            }
        }
        return itens;
    }
}
