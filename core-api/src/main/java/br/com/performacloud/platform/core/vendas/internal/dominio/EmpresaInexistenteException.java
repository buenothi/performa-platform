package br.com.performacloud.platform.core.vendas.internal.dominio;

import java.util.UUID;

public class EmpresaInexistenteException extends RuntimeException {

    public EmpresaInexistenteException(UUID id) {
        super("Empresa " + id + " não encontrada; cadastre a empresa antes de converter o lead");
    }
}
