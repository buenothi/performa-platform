package br.com.performacloud.platform.core.contatos.internal.dominio;

/** Validação de CPF pelos dígitos verificadores. */
public final class Cpf {

    private Cpf() {
    }

    /** @return o CPF só com dígitos, ou exceção se for inválido */
    public static String validar(String informado) {
        String d = informado.replaceAll("\\D", "");
        if (d.length() != 11 || d.chars().distinct().count() == 1) {
            throw new IllegalArgumentException("CPF inválido");
        }
        if (digito(d, 9) != d.charAt(9) - '0' || digito(d, 10) != d.charAt(10) - '0') {
            throw new IllegalArgumentException("CPF inválido");
        }
        return d;
    }

    private static int digito(String d, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += (d.charAt(i) - '0') * (tamanho + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }
}
