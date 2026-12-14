package br.com.performacloud.platform.core.notificacoes.internal.dominio;

public class AlertaDesconhecidoException extends RuntimeException {

    public AlertaDesconhecidoException(String valor) {
        super("Alerta desconhecido: " + valor);
    }
}
