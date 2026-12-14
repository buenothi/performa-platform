package br.com.performacloud.platform.core.telefonia.internal.dominio;

/** A central não está configurada/ligada, ou a pessoa não tem ramal ativo: o softphone fica desligado. */
public class TelefoniaIndisponivelException extends RuntimeException {

    public TelefoniaIndisponivelException(String mensagem) {
        super(mensagem);
    }
}
