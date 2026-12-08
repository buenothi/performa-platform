package br.com.performacloud.platform.core.catalogo.internal.dominio;

public class CodigoEmUsoException extends RuntimeException {

    public CodigoEmUsoException(String codigo) {
        super("Já existe um serviço com o código " + codigo);
    }
}
