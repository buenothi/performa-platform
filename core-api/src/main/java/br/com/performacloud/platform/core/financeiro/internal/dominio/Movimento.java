package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;

/** Débitos e créditos somados de uma conta num intervalo. */
public record Movimento(BigDecimal debitos, BigDecimal creditos) {

    public static final Movimento NENHUM = new Movimento(Dinheiro.ZERO, Dinheiro.ZERO);

    public Movimento mais(Movimento outro) {
        return new Movimento(debitos.add(outro.debitos), creditos.add(outro.creditos));
    }

    /** Débitos menos créditos. */
    public BigDecimal liquidoDevedor() {
        return debitos.subtract(creditos);
    }

    public boolean zerado() {
        return debitos.signum() == 0 && creditos.signum() == 0;
    }
}
