package br.com.performacloud.platform.core.financeiro.internal.dominio;

/**
 * Pendente até o vencimento; vencida depois dele sem pagamento (inadimplência); recebida; cancelada; perdida (baixada
 * como perda com o cliente inadimplente, depois de esgotada a cobrança).
 */
public enum StatusDaCobranca {
    PENDENTE,
    VENCIDA,
    RECEBIDA,
    CANCELADA,
    PERDIDA;

    public boolean emAberto() {
        return this == PENDENTE || this == VENCIDA;
    }
}
