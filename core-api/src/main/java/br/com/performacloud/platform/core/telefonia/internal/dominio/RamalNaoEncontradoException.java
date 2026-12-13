package br.com.performacloud.platform.core.telefonia.internal.dominio;

public class RamalNaoEncontradoException extends RuntimeException {

    public RamalNaoEncontradoException(String usuarioId) {
        super("Esta pessoa ainda não tem ramal: " + usuarioId);
    }
}
