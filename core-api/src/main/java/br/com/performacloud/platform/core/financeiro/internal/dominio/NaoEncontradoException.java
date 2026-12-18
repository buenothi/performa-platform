package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Conta, lançamento, cobrança ou despesa que não existe (ou não é visível). */
public class NaoEncontradoException extends RuntimeException {

    public NaoEncontradoException(String mensagem) {
        super(mensagem);
    }
}
