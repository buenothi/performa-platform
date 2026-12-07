package br.com.performacloud.platform.core.clientes.internal.dominio;

/**
 * CNPJ (14 dígitos) ou CPF (11 dígitos), só números e com dígitos verificadores válidos.
 */
public record Documento(String numero) {

    public Documento {
        if (numero == null) {
            throw new DocumentoInvalidoException("Documento obrigatório");
        }
        numero = numero.replaceAll("\\D", "");
        boolean valido = switch (numero.length()) {
            case 14 -> cnpjValido(numero);
            case 11 -> cpfValido(numero);
            default -> false;
        };
        if (!valido) {
            throw new DocumentoInvalidoException("CNPJ ou CPF inválido");
        }
    }

    public TipoPessoa tipo() {
        return numero.length() == 14 ? TipoPessoa.PJ : TipoPessoa.PF;
    }

    private static boolean cnpjValido(String c) {
        if (c.chars().distinct().count() == 1) {
            return false;
        }
        int[] pesos1 = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        int[] pesos2 = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        return digito(c, pesos1) == c.charAt(12) - '0' && digito(c, pesos2) == c.charAt(13) - '0';
    }

    private static boolean cpfValido(String c) {
        if (c.chars().distinct().count() == 1) {
            return false;
        }
        int[] pesos1 = {10, 9, 8, 7, 6, 5, 4, 3, 2};
        int[] pesos2 = {11, 10, 9, 8, 7, 6, 5, 4, 3, 2};
        return digito(c, pesos1) == c.charAt(9) - '0' && digito(c, pesos2) == c.charAt(10) - '0';
    }

    private static int digito(String numero, int[] pesos) {
        int soma = 0;
        for (int i = 0; i < pesos.length; i++) {
            soma += (numero.charAt(i) - '0') * pesos[i];
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }
}
