package br.com.performacloud.platform.core.vendas.internal.adaptadores.persistencia;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.vendas.internal.dominio.Pessoa;
import br.com.performacloud.platform.core.vendas.internal.dominio.RodizioRepositorio;

/** Adaptador JDBC da porta {@link RodizioRepositorio}. */
@Repository
class RodizioJdbc implements RodizioRepositorio {

    private final JdbcClient jdbc;

    RodizioJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Participante> participantes() {
        return jdbc.sql("select pessoa_id, pessoa_nome, ultimo_lead_em from vendas.rodizio order by ordem")
                .query((rs, i) -> {
                    Timestamp t = rs.getTimestamp("ultimo_lead_em");
                    return new Participante(new Pessoa(rs.getString("pessoa_id"), rs.getString("pessoa_nome")),
                            t == null ? null : t.toInstant());
                }).list();
    }

    @Override
    public void substituir(List<Pessoa> pessoas) {
        Map<String, Instant> ultimos = new HashMap<>();
        participantes().forEach(p -> {
            if (p.ultimoLeadEm() != null) {
                ultimos.put(p.pessoa().id(), p.ultimoLeadEm());
            }
        });
        jdbc.sql("delete from vendas.rodizio").update();
        int ordem = 0;
        for (Pessoa p : pessoas) {
            Instant ultimo = ultimos.get(p.id());
            jdbc.sql("""
                            insert into vendas.rodizio (pessoa_id, pessoa_nome, ordem, ultimo_lead_em)
                            values (:id, :nome, :ordem, :ultimo)
                            """)
                    .param("id", p.id()).param("nome", p.nome()).param("ordem", ordem++)
                    .param("ultimo", ultimo == null ? null : Timestamp.from(ultimo))
                    .update();
        }
    }

    @Override
    public Optional<Pessoa> proximaDaVez(Instant agora) {
        Optional<Pessoa> vez = jdbc.sql("""
                        select pessoa_id, pessoa_nome from vendas.rodizio
                         order by ultimo_lead_em nulls first, ordem
                         limit 1
                         for update
                        """)
                .query((rs, i) -> new Pessoa(rs.getString("pessoa_id"), rs.getString("pessoa_nome"))).optional();
        vez.ifPresent(p -> jdbc.sql("update vendas.rodizio set ultimo_lead_em = :agora where pessoa_id = :id")
                .param("agora", Timestamp.from(agora)).param("id", p.id()).update());
        return vez;
    }
}
