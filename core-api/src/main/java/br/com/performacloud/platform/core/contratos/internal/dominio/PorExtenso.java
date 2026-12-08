package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Números e valores em reais por extenso, como vão no texto do contrato ("mil e duzentos reais"). */
public final class PorExtenso {

    private static final String[] UNIDADES = {"zero", "um", "dois", "três", "quatro", "cinco", "seis", "sete", "oito",
            "nove", "dez", "onze", "doze", "treze", "catorze", "quinze", "dezesseis", "dezessete", "dezoito",
            "dezenove"};
    private static final String[] DEZENAS = {"", "", "vinte", "trinta", "quarenta", "cinquenta", "sessenta",
            "setenta", "oitenta", "noventa"};
    private static final String[] CENTENAS = {"", "cento", "duzentos", "trezentos", "quatrocentos", "quinhentos",
            "seiscentos", "setecentos", "oitocentos", "novecentos"};
    private static final String[][] ESCALAS = {{"", ""}, {"mil", "mil"}, {"milhão", "milhões"},
            {"bilhão", "bilhões"}};

    private PorExtenso() {
    }

    /** Inteiro não negativo por extenso: 21 → "vinte e um". */
    public static String numero(long n) {
        if (n < 0) {
            throw new IllegalArgumentException("Número negativo não tem extenso no contrato");
        }
        if (n == 0) {
            return UNIDADES[0];
        }
        if (n >= 1_000_000_000_000L) {
            throw new IllegalArgumentException("Número grande demais para escrever por extenso");
        }
        int[] grupos = new int[4];
        for (int i = 0; i < 4; i++) {
            grupos[i] = (int) (n % 1000);
            n /= 1000;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 3; i >= 0; i--) {
            int g = grupos[i];
            if (g == 0) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(separador(grupos, i));
            }
            if (i == 1 && g == 1) {
                sb.append("mil");
                continue;
            }
            sb.append(ate999(g));
            if (i > 0) {
                sb.append(' ').append(g == 1 ? ESCALAS[i][0] : ESCALAS[i][1]);
            }
        }
        return sb.toString();
    }

    /** Valor em reais por extenso: 1200.50 → "mil e duzentos reais e cinquenta centavos". */
    public static String reais(BigDecimal valor) {
        if (valor == null) {
            return "";
        }
        BigDecimal v = valor.setScale(2, RoundingMode.HALF_EVEN);
        if (v.signum() < 0) {
            throw new IllegalArgumentException("Valor negativo não tem extenso no contrato");
        }
        long inteiro = v.longValue();
        int centavos = v.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        String parteReais = null;
        if (inteiro > 0) {
            String texto = numero(inteiro);
            boolean redondoEmMilhao = inteiro >= 1_000_000 && inteiro % 1_000_000 == 0;
            parteReais = texto + (redondoEmMilhao ? " de" : "") + (inteiro == 1 ? " real" : " reais");
        }
        String parteCentavos = centavos == 0 ? null
                : numero(centavos) + (centavos == 1 ? " centavo" : " centavos");
        if (parteReais == null && parteCentavos == null) {
            return "zero real";
        }
        if (parteReais == null) {
            return parteCentavos;
        }
        return parteCentavos == null ? parteReais : parteReais + " e " + parteCentavos;
    }

    /** "e" antes do último grupo quando ele é menor que cem ou centena redonda; senão vírgula (ou espaço após mil). */
    private static String separador(int[] grupos, int atual) {
        boolean ultimo = true;
        for (int j = atual - 1; j >= 0; j--) {
            if (grupos[j] != 0) {
                ultimo = false;
                break;
            }
        }
        int g = grupos[atual];
        if (ultimo && (g < 100 || g % 100 == 0)) {
            return " e ";
        }
        return atual == 0 ? " " : ", ";
    }

    private static String ate999(int n) {
        if (n == 100) {
            return "cem";
        }
        int c = n / 100;
        int resto = n % 100;
        StringBuilder sb = new StringBuilder();
        if (c > 0) {
            sb.append(CENTENAS[c]);
        }
        if (resto > 0) {
            if (!sb.isEmpty()) {
                sb.append(" e ");
            }
            if (resto < 20) {
                sb.append(UNIDADES[resto]);
            } else {
                sb.append(DEZENAS[resto / 10]);
                if (resto % 10 > 0) {
                    sb.append(" e ").append(UNIDADES[resto % 10]);
                }
            }
        }
        return sb.toString();
    }
}
