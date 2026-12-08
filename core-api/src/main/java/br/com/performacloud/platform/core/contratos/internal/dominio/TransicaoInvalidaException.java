package br.com.performacloud.platform.core.contratos.internal.dominio;

/** A ação não vale no status atual do contrato (por exemplo, editar um contrato já enviado). */
public class TransicaoInvalidaException extends RuntimeException {

    public TransicaoInvalidaException(String mensagem) {
        super(mensagem);
    }
}
