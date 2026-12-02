package br.com.performacloud.platform.core.auditoria;

import java.sql.Timestamp;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import br.com.performacloud.platform.core.clientes.EmpresaCriada;

/**
 * Grava eventos de domínio na trilha de auditoria. Roda depois do commit, em transação própria, com entrega
 * garantida pelo registro de publicações do Spring Modulith (outbox).
 */
@Component
class AuditoriaListener {

    private final JdbcClient jdbc;

    AuditoriaListener(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @ApplicationModuleListener
    void on(EmpresaCriada evento) {
        registrar(evento.eventId(), evento.empresaId(), evento.criadoPor(), "EMPRESA_CRIADA", "empresa",
                evento.empresaId(), Timestamp.from(evento.ocorridoEm()));
    }

    private void registrar(UUID eventId, UUID tenantId, String ator, String acao, String recurso, UUID recursoId,
                           Timestamp em) {
        jdbc.sql("""
                        insert into auditoria.evento_auditoria (id, tenant_id, ator_id, acao, recurso, recurso_id, em)
                        values (:id, :tenant, :ator, :acao, :recurso, :recursoId, :em)
                        on conflict (id) do nothing
                        """)
                .param("id", eventId)
                .param("tenant", tenantId)
                .param("ator", ator)
                .param("acao", acao)
                .param("recurso", recurso)
                .param("recursoId", recursoId)
                .param("em", em)
                .update();
    }
}
