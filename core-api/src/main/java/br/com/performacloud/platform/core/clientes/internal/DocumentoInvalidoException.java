package br.com.performacloud.platform.core.clientes.internal;

public class DocumentoInvalidoException extends RuntimeException {

    public DocumentoInvalidoException(String mensagem) {
        super(mensagem);
    }
}
