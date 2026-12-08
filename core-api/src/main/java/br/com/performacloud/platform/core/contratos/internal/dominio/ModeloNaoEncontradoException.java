package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.util.UUID;

public class ModeloNaoEncontradoException extends RuntimeException {

    public ModeloNaoEncontradoException(UUID id) {
        super("Modelo " + id + " não encontrado");
    }
}
