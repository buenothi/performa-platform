/**
 * Módulo Telefonia: o softphone do Service Manager. Cada pessoa do time tem um ramal da central em nuvem (PABX) e o
 * navegador se registra nela por SIP sobre WebSocket seguro (WebRTC). A central é configurada em Configurações &gt;
 * Telefonia (integração {@code PABX}); a senha de cada ramal fica cifrada pela API {@code configuracoes.Segredos}.
 * Sem API pública por enquanto: tudo fica em {@code internal}.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Telefonia")
package br.com.performacloud.platform.core.telefonia;
