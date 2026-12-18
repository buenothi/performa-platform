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
    TARIFAS,
    /** Dedução da receita pelos tributos da nota (Simples Nacional, ISS, PIS/COFINS). */
    TRIBUTOS_SOBRE_RECEITA,
    /** Onde a provisão dos tributos da nota fica até o pagamento da guia. */
    TRIBUTOS_A_RECOLHER,
    /** Perda com cliente inadimplente (baixa do título incobrável). */
    PERDAS_COM_CLIENTES
}
