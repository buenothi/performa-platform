package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** Um débito ou um crédito numa conta analítica. */
public record Partida(UUID contaId, Lado lado, BigDecimal valor) {

    public Partida {
        Objects.requireNonNull(contaId, "Conta da partida obrigatória");
        Objects.requireNonNull(lado, "Débito ou crédito obrigatório");
        valor = Dinheiro.positivo(valor, "Valor da partida");
    }

    public static Partida debito(UUID conta, BigDecimal valor) {
        return new Partida(conta, Lado.D, valor);
    }

    public static Partida credito(UUID conta, BigDecimal valor) {
        return new Partida(conta, Lado.C, valor);
    }

    /** Valor com sinal: débito positivo, crédito negativo. */
    public BigDecimal comSinal() {
        return lado == Lado.D ? valor : valor.negate();
    }
}
