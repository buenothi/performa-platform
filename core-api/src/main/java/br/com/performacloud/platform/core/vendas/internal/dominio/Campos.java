package br.com.performacloud.platform.core.vendas.internal.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** Limpeza e validação dos campos de texto do módulo. Mensagens em português, prontas para a tela. */
final class Campos {

    private Campos() {
    }

    static String texto(String valor, String campo, int maximo, boolean obrigatorio) {
        if (valor == null || valor.isBlank()) {
            if (obrigatorio) {
                throw new IllegalArgumentException("Informe " + campo);
            }
            return null;
        }
        String v = valor.strip();
        if (v.length() > maximo) {
            throw new IllegalArgumentException(primeiraMaiuscula(campo) + " passa de " + maximo + " caracteres");
        }
        return v;
    }

    /** CNPJ ou CPF, só os dígitos. A validação completa fica para o cadastro da empresa, na conversão. */
    static String documento(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String d = valor.replaceAll("\\D", "");
        if (d.length() != 11 && d.length() != 14) {
            throw new IllegalArgumentException("CNPJ ou CPF incompleto: informe 14 ou 11 dígitos, ou deixe em branco");
        }
        return d;
    }

    /** Telefone com DDD (e DDI opcional), só os dígitos. */
    static String telefone(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String d = valor.replaceAll("\\D", "");
        if (d.length() < 10 || d.length() > 13) {
            throw new IllegalArgumentException(primeiraMaiuscula(campo) + " inválido: use DDD e número");
        }
        return d;
    }

    static String email(String valor) {
        String v = texto(valor, "o e-mail", 200, false);
        if (v != null && !v.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("E-mail inválido");
        }
        return v == null ? null : v.toLowerCase(Locale.ROOT);
    }

    static BigDecimal valor(BigDecimal v) {
        if (v == null) {
            return null;
        }
        if (v.signum() < 0) {
            throw new IllegalArgumentException("O valor estimado não pode ser negativo");
        }
        return v.setScale(2, RoundingMode.HALF_EVEN);
    }

    private static String primeiraMaiuscula(String campo) {
        String c = campo.startsWith("o ") || campo.startsWith("a ") ? campo.substring(2) : campo;
        return Character.toUpperCase(c.charAt(0)) + c.substring(1);
    }
}
