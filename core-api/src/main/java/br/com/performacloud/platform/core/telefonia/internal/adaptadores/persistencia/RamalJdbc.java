package br.com.performacloud.platform.core.telefonia.internal.adaptadores.persistencia;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.telefonia.internal.dominio.Ramal;
import br.com.performacloud.platform.core.telefonia.internal.dominio.RamalRepositorio;

/** Adaptador JDBC da porta {@link RamalRepositorio}. */
@Repository
class RamalJdbc implements RamalRepositorio {

    private static final String SELECT = """
            select usuario_id, numero, usuario_sip, nome_exibicao, senha_cifrada, ativo, atualizado_em, atualizado_por, versao
              from telefonia.ramal
            """;

    private final JdbcClient jdbc;

    RamalJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Ramal> listar() {
        return jdbc.sql(SELECT + " order by numero").query((rs, i) -> linha(rs)).list();
    }

    @Override
    public Optional<Ramal> buscar(String usuarioId) {
        return jdbc.sql(SELECT + " where usuario_id = :u").param("u", usuarioId).query((rs, i) -> linha(rs)).optional();
    }

    @Override
    public boolean numeroEmUso(String numero, String excetoUsuarioId) {
        return jdbc.sql("select count(*) from telefonia.ramal where numero = :n and usuario_id <> :u")
                .param("n", numero).param("u", excetoUsuarioId).query(Integer.class).single() > 0;
    }

    @Override
    public Ramal salvar(Ramal r, boolean novo) {
        String sql = novo ? """
                insert into telefonia.ramal (usuario_id, numero, usuario_sip, nome_exibicao, senha_cifrada, ativo,
                    criado_em, atualizado_em, atualizado_por, versao)
                values (:u, :numero, :sip, :nome, :senha, :ativo, :em, :em, :por, 0)
                """ : """
                update telefonia.ramal set numero = :numero, usuario_sip = :sip, nome_exibicao = :nome,
                    senha_cifrada = :senha, ativo = :ativo, atualizado_em = :em, atualizado_por = :por, versao = versao + 1
                 where usuario_id = :u and versao = :versao
                """;
        int linhas = jdbc.sql(sql)
                .param("u", r.usuarioId()).param("numero", r.numero()).param("sip", r.usuarioSip())
                .param("nome", r.nomeExibicao()).param("senha", r.senhaCifrada()).param("ativo", r.ativo())
                .param("em", Timestamp.from(r.atualizadoEm())).param("por", r.atualizadoPor()).param("versao", r.versao())
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Ramal", null);
        }
        return buscar(r.usuarioId()).orElseThrow();
    }

    @Override
    public void remover(String usuarioId) {
        jdbc.sql("delete from telefonia.ramal where usuario_id = :u").param("u", usuarioId).update();
    }

    private static Ramal linha(ResultSet rs) throws SQLException {
        return new Ramal(rs.getString("usuario_id"),
                new Ramal.Dados(rs.getString("numero"), rs.getString("usuario_sip"), rs.getString("nome_exibicao"),
                        rs.getBoolean("ativo")),
                rs.getString("senha_cifrada"), rs.getTimestamp("atualizado_em").toInstant(), rs.getString("atualizado_por"),
                rs.getLong("versao"));
    }
}
