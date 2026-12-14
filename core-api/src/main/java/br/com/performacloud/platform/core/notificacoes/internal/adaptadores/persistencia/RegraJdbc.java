package br.com.performacloud.platform.core.notificacoes.internal.adaptadores.persistencia;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Canal;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Destino;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.RegraDeAlerta;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.RegraRepositorio;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.TipoDeAlerta;

/** Adaptador JDBC: regra em {@code regra}, destinos em {@code regra_destino}. */
@Repository
class RegraJdbc implements RegraRepositorio {

    private final JdbcClient jdbc;

    RegraJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private record Linha(boolean ativa, Integer dias, long versao, Timestamp em, String por) {
    }

    @Override
    public Optional<RegraDeAlerta> buscar(TipoDeAlerta tipo) {
        return jdbc.sql("select ativa, dias, versao, atualizado_em, atualizado_por from notificacoes.regra where tipo = :t")
                .param("t", tipo.name())
                .query((rs, i) -> new Linha(rs.getBoolean(1), (Integer) rs.getObject(2), rs.getLong(3), rs.getTimestamp(4), rs.getString(5)))
                .optional()
                .map(l -> new RegraDeAlerta(tipo, l.ativa(), l.dias(), destinos(tipo), l.versao(), l.em().toInstant(), l.por()));
    }

    private List<Destino> destinos(TipoDeAlerta tipo) {
        return jdbc.sql("select canal, para from notificacoes.regra_destino where tipo = :t order by ordem")
                .param("t", tipo.name())
                .query((rs, i) -> new Destino(Canal.valueOf(rs.getString(1)), rs.getString(2)))
                .list();
    }

    @Override
    public RegraDeAlerta salvar(RegraDeAlerta r) {
        int linhas;
        if (r.versao() == 0 && buscar(r.tipo()).isEmpty()) {
            linhas = jdbc.sql("""
                            insert into notificacoes.regra (tipo, ativa, dias, versao, atualizado_em, atualizado_por)
                            values (:t, :ativa, :dias, 1, :em, :por) on conflict (tipo) do nothing
                            """)
                    .param("t", r.tipo().name()).param("ativa", r.ativa()).param("dias", r.dias())
                    .param("em", Timestamp.from(r.atualizadoEm())).param("por", r.atualizadoPor())
                    .update();
        } else {
            linhas = jdbc.sql("""
                            update notificacoes.regra set ativa = :ativa, dias = :dias, versao = versao + 1,
                                   atualizado_em = :em, atualizado_por = :por
                             where tipo = :t and versao = :versao
                            """)
                    .param("t", r.tipo().name()).param("ativa", r.ativa()).param("dias", r.dias())
                    .param("em", Timestamp.from(r.atualizadoEm())).param("por", r.atualizadoPor()).param("versao", r.versao())
                    .update();
        }
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Alerta " + r.tipo().nome(), null);
        }
        jdbc.sql("delete from notificacoes.regra_destino where tipo = :t").param("t", r.tipo().name()).update();
        List<Destino> destinos = r.destinos();
        for (int i = 0; i < destinos.size(); i++) {
            jdbc.sql("insert into notificacoes.regra_destino (tipo, ordem, canal, para) values (:t, :o, :c, :p)")
                    .param("t", r.tipo().name()).param("o", i).param("c", destinos.get(i).canal().name())
                    .param("p", destinos.get(i).para())
                    .update();
        }
        return buscar(r.tipo()).orElseThrow();
    }
}
