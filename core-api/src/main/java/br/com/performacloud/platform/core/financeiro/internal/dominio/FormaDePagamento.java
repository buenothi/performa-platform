package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Como o cliente paga. Indefinida deixa o cliente escolher (boleto, Pix ou cartão) na página do banco. */
public enum FormaDePagamento {
    BOLETO,
    PIX,
    CARTAO,
    INDEFINIDA
}
