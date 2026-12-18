package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Balancete de verificação: saldo anterior, débitos e créditos do período e saldo atual de cada conta, com as
 * sintéticas somando as filhas. Pelas partidas dobradas, o total de débitos é igual ao de créditos.
 *
 * @param fechado débitos = créditos e soma dos saldos devedores = soma dos credores
 */
public record Balancete(LocalDate de, LocalDate ate, List<Linha> linhas, BigDecimal totalDebitos,
                        BigDecimal totalCreditos, BigDecimal saldosDevedores, BigDecimal saldosCredores,
                        boolean fechado) {

    /**
     * Saldos na natureza da conta (positivo = saldo normal; negativo = saldo invertido, ex.: banco a descoberto).
     */
    public record Linha(UUID contaId, String codigo, String nome, int nivel, TipoDeConta tipo, GrupoContabil grupo,
                        Natureza natureza, BigDecimal saldoAnterior, BigDecimal debitos, BigDecimal creditos,
                        BigDecimal saldoAtual) {
    }

    /**
     * @param anteriores movimentos até o dia anterior ao início
     * @param doPeriodo  movimentos do período
     * @param comZeradas inclui contas sem saldo nem movimento
     */
    public static Balancete montar(PlanoDeContas plano, Map<UUID, Movimento> anteriores,
                                   Map<UUID, Movimento> doPeriodo, LocalDate de, LocalDate ate, boolean comZeradas) {
        Map<UUID, Movimento> ant = Somas.acumular(plano, anteriores);
        Map<UUID, Movimento> per = Somas.acumular(plano, doPeriodo);
        List<Linha> linhas = new ArrayList<>();
        BigDecimal debitos = Dinheiro.ZERO;
        BigDecimal creditos = Dinheiro.ZERO;
        BigDecimal devedores = Dinheiro.ZERO;
        BigDecimal credores = Dinheiro.ZERO;
        for (Conta c : plano.contas()) {
            Movimento a = ant.getOrDefault(c.id(), Movimento.NENHUM);
            Movimento p = per.getOrDefault(c.id(), Movimento.NENHUM);
            Movimento atual = a.mais(p);
            if (!comZeradas && a.liquidoDevedor().signum() == 0 && p.zerado()) {
                continue;
            }
            linhas.add(new Linha(c.id(), c.codigo(), c.nome(), c.nivel(), c.tipo(), c.grupo(), c.natureza(),
                    c.natureza().saldo(a.debitos(), a.creditos()), p.debitos(), p.creditos(),
                    c.natureza().saldo(atual.debitos(), atual.creditos())));
            if (c.tipo() == TipoDeConta.ANALITICA) {
                debitos = debitos.add(p.debitos());
                creditos = creditos.add(p.creditos());
                BigDecimal liquido = atual.liquidoDevedor();
                if (liquido.signum() > 0) {
                    devedores = devedores.add(liquido);
                } else {
                    credores = credores.add(liquido.negate());
                }
            }
        }
        return new Balancete(de, ate, linhas, debitos, creditos, devedores, credores,
                debitos.compareTo(creditos) == 0 && devedores.compareTo(credores) == 0);
    }

    /** Soma das filhas nas mães. */
    static final class Somas {

        private Somas() {
        }

        static Map<UUID, Movimento> acumular(PlanoDeContas plano, Map<UUID, Movimento> proprios) {
            Map<UUID, Movimento> total = new HashMap<>();
            proprios.forEach((contaId, m) -> {
                for (Conta c : plano.linhagem(contaId)) {
                    total.merge(c.id(), m, Movimento::mais);
                }
            });
            return total;
        }
    }
}
