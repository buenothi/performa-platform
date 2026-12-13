package br.com.performacloud.platform.core.agenda.internal.adaptadores.persistencia;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.agenda.internal.dominio.Conexao;
import br.com.performacloud.platform.core.agenda.internal.dominio.ConexaoRepositorio;
import br.com.performacloud.platform.core.agenda.internal.dominio.Provedor;

/** Adaptador JDBC de {@code agenda.conexao}. Os tokens já chegam cifrados. */
@Repository
class ConexaoJdbc implements ConexaoRepositorio {

    private static final String COLUNAS = """
            id, usuario_id, provedor, conta, refresh_token, access_token, access_token_expira_em, escopos, situacao,
            conectada_em, atualizada_em""";

    private final JdbcClient jdbc;

    ConexaoJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Conexao> daPessoa(String usuarioId) {
        return jdbc.sql("select " + COLUNAS + " from agenda.conexao where usuario_id = :u order by provedor")
                .param("u", usuarioId)
                .query(ConexaoJdbc::conexao)
                .list();
    }

    @Override
    public Optional<Conexao> buscar(String usuarioId, Provedor provedor) {
        return jdbc.sql("select " + COLUNAS + " from agenda.conexao where usuario_id = :u and provedor = :p")
                .param("u", usuarioId).param("p", provedor.name())
                .query(ConexaoJdbc::conexao)
                .optional();
    }

    @Override
    public void salvar(Conexao c) {
        jdbc.sql("""
                        insert into agenda.conexao (id, usuario_id, provedor, conta, refresh_token, access_token,
                            access_token_expira_em, escopos, situacao, conectada_em, atualizada_em)
                        values (:id, :u, :p, :conta, :refresh, :access, :expira, :escopos, :situacao, :conectada, :atualizada)
                        on conflict (usuario_id, provedor) do update set id = excluded.id, conta = excluded.conta,
                            refresh_token = excluded.refresh_token, access_token = excluded.access_token,
                            access_token_expira_em = excluded.access_token_expira_em, escopos = excluded.escopos,
                            situacao = excluded.situacao, conectada_em = excluded.conectada_em,
                            atualizada_em = excluded.atualizada_em
                        """)
                .param("id", c.id()).param("u", c.usuarioId()).param("p", c.provedor().name()).param("conta", c.conta())
                .param("refresh", c.refreshTokenCifrado()).param("access", c.accessTokenCifrado())
                .param("expira", c.accessTokenExpiraEm() == null ? null : Timestamp.from(c.accessTokenExpiraEm()))
                .param("escopos", c.escopos()).param("situacao", c.situacao().name())
                .param("conectada", Timestamp.from(c.conectadaEm())).param("atualizada", Timestamp.from(c.atualizadaEm()))
                .update();
    }

    @Override
    public void remover(String usuarioId, Provedor provedor) {
        jdbc.sql("delete from agenda.conexao where usuario_id = :u and provedor = :p")
                .param("u", usuarioId).param("p", provedor.name())
                .update();
    }

    private static Conexao conexao(ResultSet rs, int linha) throws SQLException {
        Timestamp expira = rs.getTimestamp("access_token_expira_em");
        return new Conexao(rs.getObject("id", java.util.UUID.class), rs.getString("usuario_id"),
                Provedor.valueOf(rs.getString("provedor")), rs.getString("conta"), rs.getString("refresh_token"),
                rs.getString("access_token"), expira == null ? null : expira.toInstant(), rs.getString("escopos"),
                Conexao.Situacao.valueOf(rs.getString("situacao")), rs.getTimestamp("conectada_em").toInstant(),
                rs.getTimestamp("atualizada_em").toInstant());
    }
}
