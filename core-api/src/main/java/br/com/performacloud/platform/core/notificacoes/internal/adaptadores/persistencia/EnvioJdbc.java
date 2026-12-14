package br.com.performacloud.platform.core.notificacoes.internal.adaptadores.persistencia;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.notificacoes.internal.dominio.Canal;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Destino;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Envio;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.EnvioRepositorio;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Mensagem;

/** Adaptador JDBC da fila de envios. */
@Repository
class EnvioJdbc implements EnvioRepositorio {

    private static final String SELECT = """
            select id, chave, canal, para, origem, titulo, texto, link, status, tentativas, proxima_tentativa,
                   ultimo_erro, criado_em, enviado_em
              from notificacoes.envio
            """;

    private final JdbcClient jdbc;

    EnvioJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean enfileirar(Envio e) {
        return jdbc.sql("""
                        insert into notificacoes.envio (id, chave, canal, para, origem, titulo, texto, link, status,
                            tentativas, proxima_tentativa, criado_em)
                        values (:id, :chave, :canal, :para, :origem, :titulo, :texto, :link, :status, :tentativas, :proxima, :criado)
                        on conflict on constraint uq_envio_chave_destino do nothing
                        """)
                .param("id", e.id()).param("chave", e.chave()).param("canal", e.destino().canal().name())
                .param("para", e.destino().para()).param("origem", e.origem()).param("titulo", e.mensagem().titulo())
                .param("texto", e.mensagem().texto()).param("link", e.mensagem().link()).param("status", e.status().name())
                .param("tentativas", e.tentativas()).param("proxima", ts(e.proximaTentativa())).param("criado", ts(e.criadoEm()))
                .update() > 0;
    }

    @Override
    public List<UUID> devidos(Instant agora, int limite) {
        return jdbc.sql("""
                        select id from notificacoes.envio
                         where status = 'PENDENTE' and proxima_tentativa <= :agora
                         order by proxima_tentativa limit :limite
                        """)
                .param("agora", ts(agora)).param("limite", limite)
                .query(UUID.class).list();
    }

    @Override
    public Optional<Envio> buscar(UUID id) {
        return jdbc.sql(SELECT + " where id = :id").param("id", id).query((rs, i) -> linha(rs)).optional();
    }

    @Override
    public void atualizar(Envio e) {
        jdbc.sql("""
                        update notificacoes.envio set status = :status, tentativas = :tentativas,
                               proxima_tentativa = :proxima, ultimo_erro = :erro, enviado_em = :enviado
                         where id = :id
                        """)
                .param("id", e.id()).param("status", e.status().name()).param("tentativas", e.tentativas())
                .param("proxima", ts(e.proximaTentativa())).param("erro", e.ultimoErro()).param("enviado", ts(e.enviadoEm()))
                .update();
    }

    @Override
    public List<Envio> recentes(Envio.Status status, int limite) {
        return jdbc.sql(SELECT + " where (cast(:status as varchar) is null or status = cast(:status as varchar))"
                        + " order by criado_em desc limit :limite")
                .param("status", status == null ? null : status.name()).param("limite", limite)
                .query((rs, i) -> linha(rs)).list();
    }

    @Override
    public int apagarAntesDe(Instant antes) {
        return jdbc.sql("delete from notificacoes.envio where criado_em < :antes and status <> 'PENDENTE'")
                .param("antes", ts(antes)).update();
    }

    private static Envio linha(ResultSet rs) throws SQLException {
        return new Envio(rs.getObject("id", UUID.class), rs.getString("chave"),
                new Destino(Canal.valueOf(rs.getString("canal")), rs.getString("para")), rs.getString("origem"),
                new Mensagem(rs.getString("titulo"), rs.getString("texto"), rs.getString("link")),
                Envio.Status.valueOf(rs.getString("status")), rs.getInt("tentativas"), instante(rs, "proxima_tentativa"),
                rs.getString("ultimo_erro"), instante(rs, "criado_em"), instante(rs, "enviado_em"));
    }

    static Instant instante(ResultSet rs, String coluna) throws SQLException {
        Timestamp t = rs.getTimestamp(coluna);
        return t == null ? null : t.toInstant();
    }

    static Timestamp ts(Instant i) {
        return i == null ? null : Timestamp.from(i);
    }
}
