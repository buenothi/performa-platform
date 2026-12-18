package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Validação de textos livres. */
final class Textos {

    private Textos() {
    }

    static String obrigatorio(String v, String campo, int max) {
        String t = opcional(v, campo, max);
        if (t == null) {
            throw new IllegalArgumentException(campo + " obrigatório");
        }
        return t;
    }

    static String opcional(String v, String campo, int max) {
        if (v == null || v.isBlank()) {
            return null;
        }
        String t = v.strip();
        if (t.length() > max) {
            throw new IllegalArgumentException(campo + " passa de " + max + " caracteres");
        }
        return t;
    }
}
