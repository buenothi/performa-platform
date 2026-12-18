package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** De onde veio o lançamento. Os automáticos apontam o título (cobrança ou despesa) em {@code origemId}. */
public enum OrigemDoLancamento {
    MANUAL,
    FATURAMENTO,
    RECEBIMENTO,
    DESPESA,
    PAGAMENTO,
    ESTORNO
}
