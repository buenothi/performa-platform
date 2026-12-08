package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.util.UUID;

public class ContratoNaoEncontradoException extends RuntimeException {

    public ContratoNaoEncontradoException(UUID id) {
        super("Contrato " + id + " não encontrado");
    }
}
