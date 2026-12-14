/**
 * Módulo Agenda: cada pessoa do time conecta a própria agenda (Google ou Outlook/Microsoft 365, por OAuth) e vê os
 * eventos no Service Manager. Os provedores ficam atrás da porta {@code ClienteDeAgenda}; outro provedor (CalDAV,
 * Zoho...) é um adaptador novo. As credenciais do app OAuth vêm de Configurações &gt; Integrações e os tokens de cada
 * pessoa ficam cifrados com a chave da plataforma ({@code configuracoes.Segredos}).
 * API pública: {@link Agendas} e {@link EventoDeAgenda}, para o funil de vendas ler e, depois, criar follow-ups.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Agenda")
package br.com.performacloud.platform.core.agenda;
