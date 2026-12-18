package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Onde a cobrança é controlada: no banco de cobrança (Asaas) ou só aqui, com baixa à mão. */
public enum Gateway {
    MANUAL,
    ASAAS
}
