package br.com.performacloud.platform.core.vendas.internal.dominio;

import java.util.UUID;

public class LeadNaoEncontradoException extends RuntimeException {

    public LeadNaoEncontradoException(UUID id) {
        super("Lead " + id + " não encontrado");
    }
}
