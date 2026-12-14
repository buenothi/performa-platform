package br.com.performacloud.platform.core.agenda.internal.adaptadores.persistencia;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.agenda.internal.dominio.AutorizacaoPendente;
import br.com.performacloud.platform.core.agenda.internal.dominio.AutorizacaoPendenteRepositorio;
import br.com.performacloud.platform.core.agenda.internal.dominio.Provedor;

/** Adaptador JDBC de {@code agenda.autorizacao_pendente}. Consumir é um {@code delete ... returning}: uso único. */
@Repository
class AutorizacaoPendenteJdbc implements AutorizacaoPendenteRepositorio {

    private final JdbcClient jdbc;

    AutorizacaoPendenteJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void guardar(AutorizacaoPendente a) {
        jdbc.sql("""
                        insert into agenda.autorizacao_pendente (hash_do_state, usuario_id, provedor, verificador, expira_em)
                        values (:h, :u, :p, :v, :e)
                        """)
                .param("h", a.hashDoState()).param("u", a.usuarioId()).param("p", a.provedor().name())
                .param("v", a.verificador()).param("e", Timestamp.from(a.expiraEm()))
                .update();
    }

    @Override
    public Optional<AutorizacaoPendente> consumir(String hashDoState) {
        return jdbc.sql("""
                        delete from agenda.autorizacao_pendente where hash_do_state = :h
                        returning hash_do_state, usuario_id, provedor, verificador, expira_em
                        """)
                .param("h", hashDoState)
                .query((rs, i) -> new AutorizacaoPendente(rs.getString(1), rs.getString(2), Provedor.valueOf(rs.getString(3)),
                        rs.getString(4), rs.getTimestamp(5).toInstant()))
                .optional();
    }

    @Override
    public void apagarVencidas(Instant agora) {
        jdbc.sql("delete from agenda.autorizacao_pendente where expira_em < :agora")
                .param("agora", Timestamp.from(agora))
                .update();
    }
}
