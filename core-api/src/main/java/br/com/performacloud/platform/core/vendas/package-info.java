/**
 * Módulo Vendas: o funil de leads do time Performa (Facebook, Instagram, LinkedIn, WhatsApp, indicação...), com
 * tarefas de prospecção e follow-up e a linha do tempo de cada lead. O lead ganho vira empresa no módulo Clientes.
 * API pública: {@link CapturaDeLeads} (porta de entrada da captura: página pública e anúncios) e os eventos deste
 * pacote ({@link LeadConvertido}, {@link LeadRecebido}). O resto fica em {@code internal}.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Vendas")
package br.com.performacloud.platform.core.vendas;
