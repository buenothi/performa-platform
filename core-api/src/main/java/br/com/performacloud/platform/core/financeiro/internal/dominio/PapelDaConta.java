package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Contas que a automação usa. Cada papel aponta para uma conta analítica do plano (o time pode trocar qual). */
public enum PapelDaConta {
    CAIXA,
    /** Conta bancária padrão dos recebimentos à mão e dos pagamentos. */
    BANCO_PADRAO,
    /** Onde caem os recebimentos do banco de cobrança (saldo no Asaas). */
    BANCO_COBRANCA,
    CLIENTES,
    FORNECEDORES,
    LUCROS_ACUMULADOS,
    RECEITA_MENSALIDADE,
    RECEITA_IMPLANTACAO,
    RECEITA_AVULSA,
    DESCONTOS,
    JUROS_RECEBIDOS,
    TARIFAS
}
