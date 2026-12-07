package br.com.performacloud.platform.core.clientes.internal.dominio;

public class DocumentoInvalidoException extends RuntimeException {

    public DocumentoInvalidoException(String mensagem) {
        super(mensagem);
    }
}
