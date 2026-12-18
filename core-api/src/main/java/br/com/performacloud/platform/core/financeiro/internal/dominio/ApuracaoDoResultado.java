package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Apuração do resultado no encerramento do exercício (Lei 6.404, art. 189 a 191; ITG 2000): cada conta de receita e
 * de custo/despesa é zerada contra Lucros ou prejuízos acumulados. Lucro credita o PL; prejuízo debita.
 *
 * @param resultado receitas menos custos e despesas do exercício
 * @param partidas  vazio quando não houve movimento de resultado
 */
public record ApuracaoDoResultado(BigDecimal resultado, List<Partida> partidas) {

    public static ApuracaoDoResultado apurar(PlanoDeContas plano, Map<UUID, Movimento> doExercicio,
                                             UUID lucrosAcumulados) {
        List<Partida> partidas = new ArrayList<>();
        BigDecimal resultado = Dinheiro.ZERO;
        for (Conta c : plano.contas()) {
            if (!c.grupo().resultado() || c.tipo() != TipoDeConta.ANALITICA) {
                continue;
            }
            Movimento m = doExercicio.get(c.id());
            if (m == null) {
                continue;
            }
            // Saldo credor (receita) positivo; devedor (custo, despesa, dedução) negativo.
            BigDecimal credor = m.creditos().subtract(m.debitos());
            if (credor.signum() > 0) {
                partidas.add(Partida.debito(c.id(), credor));
            } else if (credor.signum() < 0) {
                partidas.add(Partida.credito(c.id(), credor.negate()));
            }
            resultado = resultado.add(credor);
        }
        if (resultado.signum() > 0) {
            partidas.add(Partida.credito(lucrosAcumulados, resultado));
        } else if (resultado.signum() < 0) {
            partidas.add(Partida.debito(lucrosAcumulados, resultado.negate()));
        } else if (!partidas.isEmpty()) {
            // Resultado zero com movimento: as próprias contas de resultado se compensam entre si.
            boolean temDebito = partidas.stream().anyMatch(p -> p.lado() == Lado.D);
            boolean temCredito = partidas.stream().anyMatch(p -> p.lado() == Lado.C);
            if (!temDebito || !temCredito) {
                partidas.clear();
            }
        }
        return new ApuracaoDoResultado(Dinheiro.duasCasas(resultado), List.copyOf(partidas));
    }
}
