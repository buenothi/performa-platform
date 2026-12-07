package br.com.performacloud.platform.core.contatos.internal.dominio;

import java.util.UUID;

/** A empresa do contato não existe ou não é visível no tenant atual. */
public class EmpresaInexistenteException extends RuntimeException {

    public EmpresaInexistenteException(UUID id) {
        super("Empresa " + id + " não encontrada");
    }
}
