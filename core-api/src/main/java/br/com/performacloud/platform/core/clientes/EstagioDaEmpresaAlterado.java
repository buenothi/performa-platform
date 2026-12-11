package br.com.performacloud.platform.core.clientes;

import java.time.Instant;
import java.util.UUID;

/**
 * A empresa mudou de estágio no ciclo de vida (por exemplo, de PROPOSTA para ONBOARDING).
 * {@code motivo} é opcional e vem de quem fez a mudança (obrigatório na tela para Suspenso e Encerrado).
 */
public record EstagioDaEmpresaAlterado(UUID eventId, UUID empresaId, String ator, String de, String para,
                                       String motivo, Instant ocorridoEm) {
}
