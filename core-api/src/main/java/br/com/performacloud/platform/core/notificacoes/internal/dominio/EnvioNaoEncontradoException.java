package br.com.performacloud.platform.core.notificacoes.internal.dominio;

import java.util.UUID;

public class EnvioNaoEncontradoException extends RuntimeException {

    public EnvioNaoEncontradoException(UUID id) {
        super("Envio " + id + " não encontrado");
    }
}
