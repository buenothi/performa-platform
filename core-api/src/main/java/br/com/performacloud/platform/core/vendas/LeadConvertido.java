package br.com.performacloud.platform.core.vendas;

import java.time.Instant;
import java.util.UUID;

/** Publicado quando um lead ganho vira empresa (cliente). Liga a venda ao cadastro, para relatórios por canal. */
public record LeadConvertido(UUID eventId, UUID leadId, UUID empresaId, String canal, String campanha, String ator,
                             Instant ocorridoEm) {
}
