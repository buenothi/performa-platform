package br.com.performacloud.platform.core.catalogo.internal.dominio;

import java.util.UUID;

public class ServicoNaoEncontradoException extends RuntimeException {

    public ServicoNaoEncontradoException(UUID id) {
        super("Serviço " + id + " não está no catálogo");
    }
}
