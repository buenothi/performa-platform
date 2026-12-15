package br.com.performacloud.platform.core.vendas;

import java.time.Instant;
import java.util.UUID;

/**
 * Publicado quando um lead chega pela captura (página pública, anúncio): o módulo Notificações avisa o time.
 *
 * @param repetido a pessoa já tinha um lead em aberto e preencheu de novo; nada foi criado
 * @param responsavelNome quem ficou com o lead pelo rodízio (nulo se o rodízio está vazio)
 */
public record LeadRecebido(UUID eventId, UUID leadId, String nome, String empresa, String canal, String campanha,
                           String responsavelNome, boolean repetido, Instant ocorridoEm) {
}
