/**
 * Módulo Financeiro: a escrituração da própria Performa em partidas dobradas (plano de contas livre, lançamentos e
 * estornos), as receitas que nascem do faturamento automático dos contratos ativos (cobranças enviadas ao Asaas ou
 * controladas à mão), as despesas a pagar, o controle diário de adimplência e os relatórios: livro-caixa, razão,
 * balancete, balanço patrimonial, DRE e fluxo de caixa. Lê os contratos pela API pública {@code contratos.Contratos}.
 * Não expõe API pública ainda; tudo fica em {@code internal}.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Financeiro")
package br.com.performacloud.platform.core.financeiro;
