package br.com.performacloud.platform.core.clientes.internal.dominio;

public class DocumentoDuplicadoException extends RuntimeException {

    public DocumentoDuplicadoException() {
        super("Já existe uma empresa com este CNPJ/CPF");
    }
}
