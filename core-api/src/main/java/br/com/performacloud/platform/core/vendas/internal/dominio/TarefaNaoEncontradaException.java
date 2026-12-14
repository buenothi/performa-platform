package br.com.performacloud.platform.core.vendas.internal.dominio;

import java.util.UUID;

public class TarefaNaoEncontradaException extends RuntimeException {

    public TarefaNaoEncontradaException(UUID id) {
        super("Tarefa " + id + " não encontrada");
    }
}
