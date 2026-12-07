package br.com.performacloud.platform.core.contatos.internal.dominio;

import java.util.UUID;

public class ContatoNaoEncontradoException extends RuntimeException {

    public ContatoNaoEncontradoException(UUID id) {
        super("Contato " + id + " não encontrado");
    }
}
