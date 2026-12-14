package br.com.performacloud.platform.core.painel.internal.adaptadores.persistencia;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.painel.internal.dominio.HistoricoDeEstagios;
import br.com.performacloud.platform.core.painel.internal.dominio.MudancaDeEstagio;

@Repository
class HistoricoDeEstagiosJdbc implements HistoricoDeEstagios {

    private final JdbcClient jdbc;

    HistoricoDeEstagiosJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void registrar(UUID id, MudancaDeEstagio m) {
        jdbc.sql("""
                        insert into painel.mudanca_de_estagio (id, empresa_id, de, para, em)
                        values (:id, :empresa, :de, :para, :em)
                        on conflict (id) do nothing
                        """)
                .param("id", id)
                .param("empresa", m.empresaId())
                .param("de", m.de())
                .param("para", m.para())
                .param("em", Timestamp.from(m.em()))
                .update();
    }

    @Override
    public List<MudancaDeEstagio> todas() {
        return jdbc.sql("select empresa_id, de, para, em from painel.mudanca_de_estagio order by em")
                .query((rs, i) -> new MudancaDeEstagio(rs.getObject("empresa_id", UUID.class), rs.getString("de"),
                        rs.getString("para"), rs.getTimestamp("em").toInstant()))
                .list();
    }
}
