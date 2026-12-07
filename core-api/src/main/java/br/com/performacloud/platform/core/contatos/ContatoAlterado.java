package br.com.performacloud.platform.core.contatos;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import br.com.performacloud.platform.core.shared.TipoTenant;

/**
 * Um contato foi criado, atualizado ou removido (anonimizado). Leva só os papéis, sem dado pessoal,
 * porque vai para a trilha de auditoria.
 */
public record ContatoAlterado(UUID eventId, UUID empresaId, UUID contatoId, Tipo tipo, List<String> papeis,
                              String ator, TipoTenant atorTipo, Instant ocorridoEm) {

    public enum Tipo {
        CRIADO,
        ATUALIZADO,
        REMOVIDO
    }
}
