/**
 * Módulo Notificações: alertas e lembretes do time Performa por Slack, Microsoft Teams e WhatsApp (oficial da Meta
 * ou Evolution). Escuta eventos dos outros módulos (contrato enviado, aceito, ativado; empresa suspensa), roda
 * verificações diárias (aceite atrasado, empresa parada, resumo do dia) e dispara lembretes agendados. Tudo passa
 * por uma fila de envios com novas tentativas e histórico. Credenciais vêm de Configurações &gt; Integrações.
 * Não tem API pública: só consome eventos e APIs dos outros módulos.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Notificações")
package br.com.performacloud.platform.core.notificacoes;
