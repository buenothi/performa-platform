package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.util.UUID;

/** A empresa do contrato não existe ou não é visível no tenant atual. */
public class EmpresaNaoEncontradaException extends RuntimeException {

    public EmpresaNaoEncontradaException(UUID id) {
        super("Empresa " + id + " não encontrada");
    }
}
