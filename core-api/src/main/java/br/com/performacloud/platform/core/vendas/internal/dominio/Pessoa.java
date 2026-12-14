package br.com.performacloud.platform.core.vendas.internal.dominio;

/**
 * Alguém do time Performa (responsável, autor). O id é o {@code sub} do token; o nome fica guardado junto porque os
 * usuários moram no Auth Server e a lista do funil não pode ir buscá-lo a cada linha.
 */
public record Pessoa(String id, String nome) {

    public Pessoa {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Pessoa sem id");
        }
        nome = nome == null || nome.isBlank() ? null : nome.strip();
    }

    /** Responsável opcional: sem id, ninguém. */
    public static Pessoa opcional(String id, String nome) {
        return id == null || id.isBlank() ? null : new Pessoa(id, nome);
    }
}
