package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Pendente até o vencimento; vencida depois dele sem pagamento (inadimplência); recebida; cancelada. */
public enum StatusDaCobranca {
    PENDENTE,
    VENCIDA,
    RECEBIDA,
    CANCELADA;

    public boolean emAberto() {
        return this == PENDENTE || this == VENCIDA;
    }
}
