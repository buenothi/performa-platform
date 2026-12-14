/**
 * Módulo Painel: o início do Service Manager. Aba Hoje ("o que precisa de alguém agora?") e aba Números (o ciclo de
 * vida no período). Só lê as APIs públicas de Clientes, Contatos e Contratos e mantém uma projeção própria das
 * mudanças de estágio ({@code painel.mudanca_de_estagio}), alimentada pelos eventos de Clientes.
 * API pública: {@link PainelDoTime} (usada pelos alertas).
 */
@org.springframework.modulith.ApplicationModule(displayName = "Painel")
package br.com.performacloud.platform.core.painel;
