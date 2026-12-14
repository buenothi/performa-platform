package br.com.performacloud.platform.core.notificacoes.internal.dominio;

import java.util.UUID;

public class LembreteNaoEncontradoException extends RuntimeException {

    public LembreteNaoEncontradoException(UUID id) {
        super("Lembrete " + id + " não encontrado");
    }
}
