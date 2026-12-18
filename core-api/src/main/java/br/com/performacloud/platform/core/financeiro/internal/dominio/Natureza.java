package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Lado em que o saldo da conta cresce. */
public enum Natureza {
    DEVEDORA,
    CREDORA;

    /** Saldo na natureza da conta a partir de débitos e créditos (positivo = saldo normal). */
    public java.math.BigDecimal saldo(java.math.BigDecimal debitos, java.math.BigDecimal creditos) {
        return this == DEVEDORA ? debitos.subtract(creditos) : creditos.subtract(debitos);
    }
}
