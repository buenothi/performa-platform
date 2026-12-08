package br.com.performacloud.platform.core.contratos;

import java.time.Instant;
import java.util.UUID;

import br.com.performacloud.platform.core.shared.TipoTenant;

/**
 * O contrato mudou de status (criado, enviado, aceito, ativado, cancelado...). Vai para a trilha de auditoria; não
 * leva o motivo, que é texto livre e pode ter dado pessoal.
 *
 * @param de {@code null} quando o contrato acabou de ser criado
 */
public record StatusDoContratoAlterado(UUID eventId, UUID empresaId, UUID contratoId, String numero, String de,
                                       String para, String ator, TipoTenant atorTipo, Instant ocorridoEm) {
}
