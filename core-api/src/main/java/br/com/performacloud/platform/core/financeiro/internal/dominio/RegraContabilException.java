package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** O pedido é bem formado, mas fere uma regra da escrituração (ex.: lançar em conta sintética). */
public class RegraContabilException extends RuntimeException {

    public RegraContabilException(String mensagem) {
        super(mensagem);
    }
}
