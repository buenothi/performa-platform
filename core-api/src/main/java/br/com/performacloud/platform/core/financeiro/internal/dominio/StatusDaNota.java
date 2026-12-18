package br.com.performacloud.platform.core.financeiro.internal.dominio;

/**
 * Agendada no emissor; autorizada pela prefeitura (só aí vale); erro (corrigir e reenviar); cancelando; cancelada.
 */
public enum StatusDaNota {
    AGENDADA,
    AUTORIZADA,
    ERRO,
    CANCELANDO,
    CANCELADA;

    /** Ainda pode mudar no emissor: a rotina consulta. */
    public boolean emAndamento() {
        return this == AGENDADA || this == CANCELANDO;
    }
}
