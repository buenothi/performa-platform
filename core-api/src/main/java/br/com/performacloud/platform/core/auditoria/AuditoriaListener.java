package br.com.performacloud.platform.core.auditoria;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import br.com.performacloud.platform.core.clientes.EmpresaAtualizada;
import br.com.performacloud.platform.core.clientes.EmpresaCriada;
import br.com.performacloud.platform.core.clientes.EstagioDaEmpresaAlterado;
import br.com.performacloud.platform.core.clientes.ResponsavelDaEmpresaAlterado;
import br.com.performacloud.platform.core.contatos.ContatoAlterado;
import br.com.performacloud.platform.core.contratos.StatusDoContratoAlterado;
import br.com.performacloud.platform.core.shared.TipoTenant;
import tools.jackson.databind.json.JsonMapper;

/**
 * Grava eventos de domínio na trilha de auditoria. Roda depois do commit, em transação própria, com entrega
 * garantida pelo registro de publicações do Spring Modulith (outbox). Não grava dado pessoal: só o que mudou
 * (nomes de campos, estágios, papéis).
 */
@Component
class AuditoriaListener {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    AuditoriaListener(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @ApplicationModuleListener
    void on(EmpresaCriada evento) {
        registrar(evento.eventId(), evento.empresaId(), evento.criadoPor(), TipoTenant.OPERADOR, "EMPRESA_CRIADA",
                "empresa", evento.empresaId(), null, evento.ocorridoEm());
    }

    @ApplicationModuleListener
    void on(EmpresaAtualizada evento) {
        registrar(evento.eventId(), evento.empresaId(), evento.ator(), evento.atorTipo(), "EMPRESA_ATUALIZADA",
                "empresa", evento.empresaId(), Map.of("campos", evento.campos()), evento.ocorridoEm());
    }

    @ApplicationModuleListener
    void on(EstagioDaEmpresaAlterado evento) {
        registrar(evento.eventId(), evento.empresaId(), evento.ator(), TipoTenant.OPERADOR, "ESTAGIO_ALTERADO",
                "empresa", evento.empresaId(), evento.motivo() == null
                        ? Map.of("de", evento.de(), "para", evento.para())
                        : Map.of("de", evento.de(), "para", evento.para(), "motivo", evento.motivo()),
                evento.ocorridoEm());
    }

    @ApplicationModuleListener
    void on(ResponsavelDaEmpresaAlterado evento) {
        Map<String, Object> depois = new LinkedHashMap<>();
        depois.put("de", evento.de());
        depois.put("para", evento.para());
        registrar(evento.eventId(), evento.empresaId(), evento.ator(), TipoTenant.OPERADOR, "RESPONSAVEL_ALTERADO",
                "empresa", evento.empresaId(), depois, evento.ocorridoEm());
    }

    @ApplicationModuleListener
    void on(ContatoAlterado evento) {
        registrar(evento.eventId(), evento.empresaId(), evento.ator(), evento.atorTipo(), "CONTATO_" + evento.tipo(),
                "contato", evento.contatoId(), Map.of("papeis", evento.papeis()), evento.ocorridoEm());
    }

    @ApplicationModuleListener
    void on(StatusDoContratoAlterado evento) {
        Map<String, Object> depois = new LinkedHashMap<>();
        depois.put("numero", evento.numero());
        depois.put("de", evento.de());
        depois.put("para", evento.para());
        String acao = evento.de() == null ? "CONTRATO_CRIADO" : "CONTRATO_" + evento.para();
        registrar(evento.eventId(), evento.empresaId(), evento.ator(), evento.atorTipo(), acao, "contrato",
                evento.contratoId(), depois, evento.ocorridoEm());
    }

    private void registrar(UUID eventId, UUID tenantId, String ator, TipoTenant atorTipo, String acao, String recurso,
                           UUID recursoId, Map<String, ?> depois, Instant em) {
        jdbc.sql("""
                        insert into auditoria.evento_auditoria
                            (id, tenant_id, ator_id, ator_tipo, acao, recurso, recurso_id, depois, em)
                        values (:id, :tenant, :ator, :atorTipo, :acao, :recurso, :recursoId, cast(:depois as jsonb), :em)
                        on conflict (id) do nothing
                        """)
                .param("id", eventId)
                .param("tenant", tenantId)
                .param("ator", ator)
                .param("atorTipo", atorTipo == null ? null : atorTipo.name())
                .param("acao", acao)
                .param("recurso", recurso)
                .param("recursoId", recursoId)
                .param("depois", depois == null ? null : json.writeValueAsString(depois))
                .param("em", Timestamp.from(em))
                .update();
    }
}
