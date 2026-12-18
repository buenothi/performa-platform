package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Débito ou crédito de uma partida. */
public enum Lado {
    D,
    C;

    public Lado oposto() {
        return this == D ? C : D;
    }
}
