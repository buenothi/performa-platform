package br.com.performacloud.platform.core.configuracoes.internal.dominio;

public class IntegracaoDesconhecidaException extends RuntimeException {

    public IntegracaoDesconhecidaException(String tipo) {
        super("Integração desconhecida: " + tipo);
    }
}
