package br.com.performacloud.platform.core.clientes;

import java.time.Instant;
import java.util.UUID;

/**
 * Publicado quando o time Performa cadastra uma empresa. O id da empresa é também o id do tenant cliente.
 * Leva só o mínimo; quem precisar de mais busca pela API do módulo.
 */
public record EmpresaCriada(UUID eventId, UUID empresaId, String criadoPor, Instant ocorridoEm) {
}
