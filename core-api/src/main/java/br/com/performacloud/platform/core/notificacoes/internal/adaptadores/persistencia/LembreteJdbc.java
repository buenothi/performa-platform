package br.com.performacloud.platform.core.notificacoes.internal.adaptadores.persistencia;

import static br.com.performacloud.platform.core.notificacoes.internal.adaptadores.persistencia.EnvioJdbc.instante;
import static br.com.performacloud.platform.core.notificacoes.internal.adaptadores.persistencia.EnvioJdbc.ts;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.notificacoes.internal.dominio.Canal;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Destino;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Lembrete;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.LembreteRepositorio;

/** Adaptador JDBC dos lembretes. */
@Repository
class LembreteJdbc implements LembreteRepositorio {

    private static final String SELECT = """
            select id, empresa_id, texto, quando, canal, para, status, criado_por, criado_por_nome, criado_em, disparado_em
              from notificacoes.lembrete
            """;

    private final JdbcClient jdbc;

    LembreteJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void inserir(Lembrete l) {
        jdbc.sql("""
                        insert into notificacoes.lembrete (id, empresa_id, texto, quando, canal, para, status, criado_por,
                            criado_por_nome, criado_em)
                        values (:id, :empresa, :texto, :quando, :canal, :para, :status, :por, :nome, :em)
                        """)
                .param("id", l.id()).param("empresa", l.empresaId()).param("texto", l.texto()).param("quando", ts(l.quando()))
                .param("canal", l.destino().canal().name()).param("para", l.destino().para()).param("status", l.status().name())
                .param("por", l.criadoPor()).param("nome", l.criadoPorNome()).param("em", ts(l.criadoEm()))
                .update();
    }

    @Override
    public void atualizar(Lembrete l) {
        jdbc.sql("update notificacoes.lembrete set status = :status, disparado_em = :disparado where id = :id")
                .param("id", l.id()).param("status", l.status().name()).param("disparado", ts(l.disparadoEm()))
                .update();
    }

    @Override
    public Optional<Lembrete> buscar(UUID id) {
        return jdbc.sql(SELECT + " where id = :id").param("id", id).query((rs, i) -> linha(rs)).optional();
    }

    @Override
    public List<Lembrete> listar(UUID empresaId, boolean soAgendados, int limite) {
        return jdbc.sql(SELECT + """
                         where (cast(:empresa as uuid) is null or empresa_id = cast(:empresa as uuid))
                           and (not :soAgendados or status = 'AGENDADO')
                         order by (status = 'AGENDADO') desc, quando limit :limite
                        """)
                .param("empresa", empresaId).param("soAgendados", soAgendados).param("limite", limite)
                .query((rs, i) -> linha(rs)).list();
    }

    @Override
    public List<Lembrete> vencidos(Instant agora, int limite) {
        return jdbc.sql(SELECT + " where status = 'AGENDADO' and quando <= :agora order by quando limit :limite")
                .param("agora", ts(agora)).param("limite", limite)
                .query((rs, i) -> linha(rs)).list();
    }

    private static Lembrete linha(ResultSet rs) throws SQLException {
        return new Lembrete(rs.getObject("id", UUID.class), rs.getObject("empresa_id", UUID.class), rs.getString("texto"),
                instante(rs, "quando"), new Destino(Canal.valueOf(rs.getString("canal")), rs.getString("para")),
                Lembrete.Status.valueOf(rs.getString("status")), rs.getString("criado_por"), rs.getString("criado_por_nome"),
                instante(rs, "criado_em"), instante(rs, "disparado_em"));
    }
}
