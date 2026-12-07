package br.com.performacloud.platform.core.clientes;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import br.com.performacloud.platform.core.shared.TipoTenant;

/** Dados cadastrais da empresa mudaram. {@code campos} diz quais, sem os valores (a auditoria não guarda dado pessoal). */
public record EmpresaAtualizada(UUID eventId, UUID empresaId, String ator, TipoTenant atorTipo, List<String> campos,
                                Instant ocorridoEm) {
}
