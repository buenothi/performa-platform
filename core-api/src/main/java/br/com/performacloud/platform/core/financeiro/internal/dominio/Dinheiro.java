package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Valores em reais com duas casas. */
public final class Dinheiro {

    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private Dinheiro() {
    }

    /** Valida e normaliza um valor positivo (maior que zero) com no máximo duas casas. */
    public static BigDecimal positivo(BigDecimal v, String campo) {
        BigDecimal n = naoNegativo(v, campo);
        if (n.signum() == 0) {
            throw new IllegalArgumentException(campo + " deve ser maior que zero");
        }
        return n;
    }

    public static BigDecimal naoNegativo(BigDecimal v, String campo) {
        if (v == null) {
            throw new IllegalArgumentException(campo + " obrigatório");
        }
        if (v.signum() < 0) {
            throw new IllegalArgumentException(campo + " não pode ser negativo");
        }
        if (v.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(campo + " tem mais de duas casas decimais");
        }
        if (v.compareTo(new BigDecimal("999999999999.99")) > 0) {
            throw new IllegalArgumentException(campo + " grande demais");
        }
        return v.setScale(2, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal duasCasas(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_EVEN);
    }
}
