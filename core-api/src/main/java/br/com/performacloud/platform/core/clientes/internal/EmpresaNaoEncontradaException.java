package br.com.performacloud.platform.core.clientes.internal;

import java.util.UUID;

public class EmpresaNaoEncontradaException extends RuntimeException {

    public EmpresaNaoEncontradaException(UUID id) {
        super("Empresa " + id + " não encontrada");
    }
}
