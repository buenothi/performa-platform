package br.com.performacloud.platform.core.arquivos.internal.dominio;

/** O destino não pode ser usado: integração desligada, credencial recusada ou serviço fora do ar. */
public class DestinoIndisponivelException extends RuntimeException {

    public DestinoIndisponivelException(String mensagem) {
        super(mensagem);
    }

    public DestinoIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
