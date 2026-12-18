package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Movimento cronológico de um conjunto de contas, lançamento a lançamento, com saldo corrido. É o razão de uma conta
 * e, com as disponibilidades (caixa e bancos), o livro-caixa: entradas, saídas e saldo, com a contrapartida de cada
 * movimento. Movimentos entre as próprias contas do conjunto (ex.: transferência entre bancos) somem no consolidado.
 *
 * @param natureza sentido do saldo (devedora no livro-caixa)
 */
public record Razao(LocalDate de, LocalDate ate, Natureza natureza, BigDecimal saldoInicial, List<Linha> linhas,
                    BigDecimal totalEntradas, BigDecimal totalSaidas, BigDecimal saldoFinal) {

    /**
     * @param entrada débito nas contas do conjunto (para contas devedoras, aumenta o saldo)
     * @param saida   crédito nas contas do conjunto
     */
    public record Linha(UUID lancamentoId, long numero, LocalDate data, String historico, String documento,
                        OrigemDoLancamento origem, String contrapartida, BigDecimal entrada, BigDecimal saida,
                        BigDecimal saldo) {
    }

    /**
     * @param contas            as contas cujo movimento se acompanha
     * @param saldoInicialDevedor débitos menos créditos delas até a véspera de {@code de}
     */
    public static Razao montar(PlanoDeContas plano, Set<UUID> contas, Natureza natureza, List<Lancamento> lancamentos,
                               BigDecimal saldoInicialDevedor, LocalDate de, LocalDate ate) {
        BigDecimal saldoDevedor = saldoInicialDevedor;
        BigDecimal entradas = Dinheiro.ZERO;
        BigDecimal saidas = Dinheiro.ZERO;
        List<Linha> linhas = new ArrayList<>();
        for (Lancamento l : lancamentos) {
            BigDecimal mov = l.partidas().stream().filter(p -> contas.contains(p.contaId())).map(Partida::comSinal)
                    .reduce(Dinheiro.ZERO, BigDecimal::add);
            if (mov.signum() == 0) {
                continue;
            }
            saldoDevedor = saldoDevedor.add(mov);
            BigDecimal entrada = mov.signum() > 0 ? mov : Dinheiro.ZERO;
            BigDecimal saida = mov.signum() < 0 ? mov.negate() : Dinheiro.ZERO;
            entradas = entradas.add(entrada);
            saidas = saidas.add(saida);
            Set<String> outras = new LinkedHashSet<>();
            for (Partida p : l.partidas()) {
                if (!contas.contains(p.contaId())) {
                    outras.add(plano.conta(p.contaId()).map(Conta::rotulo).orElse("?"));
                }
            }
            linhas.add(new Linha(l.id(), l.numero() == null ? 0 : l.numero(), l.data(), l.historico(), l.documento(),
                    l.origem(), outras.stream().collect(Collectors.joining("; ")), entrada, saida,
                    sentido(natureza, saldoDevedor)));
        }
        return new Razao(de, ate, natureza, sentido(natureza, saldoInicialDevedor), linhas, entradas, saidas,
                sentido(natureza, saldoDevedor));
    }

    private static BigDecimal sentido(Natureza natureza, BigDecimal devedor) {
        return natureza == Natureza.DEVEDORA ? devedor : devedor.negate();
    }
}
