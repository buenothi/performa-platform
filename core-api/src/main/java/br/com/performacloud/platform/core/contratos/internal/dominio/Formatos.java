package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Como valores aparecem no texto do contrato: moeda, documentos, datas. */
public final class Formatos {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final String[] MESES = {"janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho",
            "agosto", "setembro", "outubro", "novembro", "dezembro"};
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private Formatos() {
    }

    /** 1234.5 → "R$ 1.234,50". */
    public static String moeda(BigDecimal valor) {
        if (valor == null) {
            return "";
        }
        DecimalFormat f = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(PT_BR));
        return "R$ " + f.format(valor.setScale(2, RoundingMode.HALF_EVEN));
    }

    /** CNPJ (14 dígitos) ou CPF (11) com máscara; outro tamanho volta como veio. */
    public static String documento(String digitos) {
        if (digitos == null) {
            return "";
        }
        String d = digitos.replaceAll("\\D", "");
        if (d.length() == 14) {
            return d.substring(0, 2) + "." + d.substring(2, 5) + "." + d.substring(5, 8) + "/" + d.substring(8, 12)
                    + "-" + d.substring(12);
        }
        if (d.length() == 11) {
            return d.substring(0, 3) + "." + d.substring(3, 6) + "." + d.substring(6, 9) + "-" + d.substring(9);
        }
        return digitos;
    }

    public static String cep(String digitos) {
        if (digitos == null) {
            return "";
        }
        String d = digitos.replaceAll("\\D", "");
        return d.length() == 8 ? d.substring(0, 5) + "-" + d.substring(5) : digitos;
    }

    /** 07/12/2026. */
    public static String data(LocalDate data) {
        return data == null ? "" : DATA.format(data);
    }

    /** "7 de dezembro de 2026"; o dia 1 vira "1º", como se escreve em contrato. */
    public static String dataPorExtenso(LocalDate data) {
        if (data == null) {
            return "";
        }
        String dia = data.getDayOfMonth() == 1 ? "1º" : String.valueOf(data.getDayOfMonth());
        return dia + " de " + MESES[data.getMonthValue() - 1] + " de " + data.getYear();
    }

    /** Converte o que vier de uma variável (número, texto) em valor; {@code null} se não der. */
    public static BigDecimal valor(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof BigDecimal b) {
            return b;
        }
        try {
            return new BigDecimal(o.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Converte o que vier de uma variável (data ou texto ISO) em data; {@code null} se não der. */
    public static LocalDate dataDe(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof LocalDate d) {
            return d;
        }
        try {
            return LocalDate.parse(o.toString().trim());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
