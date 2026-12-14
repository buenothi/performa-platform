package br.com.performacloud.platform.core.agenda.internal.dominio;

public class ProvedorDesconhecidoException extends RuntimeException {

    public ProvedorDesconhecidoException(String valor) {
        super("Agenda desconhecida: " + valor + ". Use google ou microsoft.");
    }
}
