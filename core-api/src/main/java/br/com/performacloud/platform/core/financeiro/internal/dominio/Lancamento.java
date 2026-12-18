package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Lançamento em partidas dobradas. Imutável depois de gravado (ITG 2000: sem rasuras): para corrigir, estorna-se com
 * um lançamento inverso, e os dois ficam no livro.
 *
 * @param numero      sequencial do livro, dado pelo banco ao gravar ({@code null} antes)
 * @param estornoDe   o lançamento que este estorna
 * @param estornadoPor o lançamento que estornou este
 */
public record Lancamento(UUID id, Long numero, LocalDate data, String historico, String documento,
                         OrigemDoLancamento origem, UUID origemId, UUID estornoDe, UUID estornadoPor,
                         List<Partida> partidas, Instant criadoEm, String criadoPor) {

    public Lancamento {
        Objects.requireNonNull(id);
        Objects.requireNonNull(data, "Data do lançamento obrigatória");
        Objects.requireNonNull(origem);
        partidas = List.copyOf(partidas);
    }

    /** Valida e monta um lançamento novo: pelo menos um débito e um crédito, com totais iguais. */
    public static Lancamento novo(UUID id, LocalDate data, String historico, String documento,
                                  OrigemDoLancamento origem, UUID origemId, UUID estornoDe, List<Partida> partidas,
                                  String autor, Instant agora) {
        if (data == null) {
            throw new IllegalArgumentException("Data do lançamento obrigatória");
        }
        if (data.getYear() < 2000 || data.getYear() > 2100) {
            throw new IllegalArgumentException("Data do lançamento fora do intervalo aceito");
        }
        if (partidas == null || partidas.size() < 2) {
            throw new RegraContabilException("O lançamento precisa de pelo menos um débito e um crédito");
        }
        if (partidas.size() > 100) {
            throw new IllegalArgumentException("Lançamento com partidas demais (máximo 100)");
        }
        boolean temDebito = partidas.stream().anyMatch(p -> p.lado() == Lado.D);
        boolean temCredito = partidas.stream().anyMatch(p -> p.lado() == Lado.C);
        if (!temDebito || !temCredito) {
            throw new RegraContabilException("O lançamento precisa de pelo menos um débito e um crédito");
        }
        BigDecimal debitos = total(partidas, Lado.D);
        BigDecimal creditos = total(partidas, Lado.C);
        if (debitos.compareTo(creditos) != 0) {
            throw new RegraContabilException("Débitos (" + debitos + ") e créditos (" + creditos
                    + ") precisam ter o mesmo total");
        }
        return new Lancamento(id, null, data, Textos.obrigatorio(historico, "Histórico", 500),
                Textos.opcional(documento, "Documento", 60), origem, origemId, estornoDe, null, partidas, agora, autor);
    }

    /** O estorno: mesmas contas e valores com débito e crédito trocados, na data informada. */
    public Lancamento estorno(UUID id, LocalDate data, String motivo, String autor, Instant agora) {
        if (estornadoPor != null) {
            throw new RegraContabilException("O lançamento " + numero + " já foi estornado");
        }
        if (estornoDe != null) {
            throw new RegraContabilException("O lançamento " + numero
                    + " já é um estorno; para refazer, faça um lançamento novo");
        }
        if (data.isBefore(this.data)) {
            throw new RegraContabilException("O estorno não pode ter data anterior ao lançamento estornado");
        }
        String m = motivo == null || motivo.isBlank() ? "" : " - " + motivo.strip();
        String historico = ("Estorno do lançamento nº " + numero + m);
        if (historico.length() > 500) {
            historico = historico.substring(0, 500);
        }
        return novo(id, data, historico, documento, OrigemDoLancamento.ESTORNO, origemId, this.id,
                partidas.stream().map(p -> new Partida(p.contaId(), p.lado().oposto(), p.valor())).toList(), autor,
                agora);
    }

    public BigDecimal total() {
        return total(partidas, Lado.D);
    }

    private static BigDecimal total(List<Partida> partidas, Lado lado) {
        return partidas.stream().filter(p -> p.lado() == lado).map(Partida::valor)
                .reduce(Dinheiro.ZERO, BigDecimal::add);
    }
}
