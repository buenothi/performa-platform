package br.com.performacloud.platform.core.auditoria;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Aba Histórico da ficha: o que aconteceu com a empresa e seus contatos, do mais recente para o mais antigo. */
@RestController
class HistoricoController {

    private static final TypeReference<Map<String, Object>> MAPA = new TypeReference<>() {
    };

    private final JdbcClient jdbc;
    private final JsonMapper json;

    HistoricoController(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @GetMapping("/api/v1/empresas/{empresaId}/historico")
    @PreAuthorize("hasAuthority('clientes:ler')")
    List<EventoHistorico> historico(@PathVariable UUID empresaId) {
        return jdbc.sql("""
                        select acao, recurso, recurso_id, ator_id, ator_tipo, depois::text as depois, em
                        from auditoria.evento_auditoria
                        where tenant_id = :empresa
                        order by em desc
                        limit 100
                        """)
                .param("empresa", empresaId)
                .query((rs, i) -> new EventoHistorico(
                        rs.getString("acao"),
                        rs.getString("recurso"),
                        rs.getObject("recurso_id", UUID.class),
                        rs.getString("ator_id"),
                        rs.getString("ator_tipo"),
                        rs.getString("depois") == null ? Map.of() : json.readValue(rs.getString("depois"), MAPA),
                        rs.getTimestamp("em").toInstant()))
                .list();
    }

    record EventoHistorico(String acao, String recurso, UUID recursoId, String atorId, String atorTipo,
                           Map<String, Object> detalhes, Instant em) {
    }
}
