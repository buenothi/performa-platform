package br.com.performacloud.platform.core.configuracoes.internal.adaptadores.persistencia;

import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.configuracoes.internal.dominio.Integracao;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.IntegracaoRepositorio;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.TipoIntegracao;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Adaptador JDBC: cabeçalho em {@code integracao}, campos em {@code integracao_valor}. */
@Repository
class IntegracaoJdbc implements IntegracaoRepositorio {

    private final JdbcClient jdbc;

    IntegracaoJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private record Cabecalho(boolean ativa, String ambiente, long versao, Timestamp em, String por) {
    }

    @Override
    public Optional<Integracao> buscar(TipoIntegracao tipo) {
        return jdbc.sql("select ativa, ambiente, versao, atualizado_em, atualizado_por from configuracoes.integracao where tipo = :t")
                .param("t", tipo.name())
                .query((rs, i) -> new Cabecalho(rs.getBoolean(1), rs.getString(2), rs.getLong(3), rs.getTimestamp(4), rs.getString(5)))
                .optional()
                .map(c -> {
                    Map<String, String> parametros = new LinkedHashMap<>();
                    Map<String, String> segredos = new LinkedHashMap<>();
                    jdbc.sql("select nome, valor, segredo from configuracoes.integracao_valor where tipo = :t order by nome")
                            .param("t", tipo.name())
                            .query(rs -> {
                                (rs.getBoolean("segredo") ? segredos : parametros).put(rs.getString("nome"), rs.getString("valor"));
                            });
                    return new Integracao(tipo, c.ativa(), c.ambiente(), parametros, segredos, c.versao(), c.em().toInstant(), c.por());
                });
    }

    @Override
    public Integracao salvar(Integracao i) {
        int linhas = jdbc.sql("""
                        insert into configuracoes.integracao (tipo, ativa, ambiente, versao, atualizado_em, atualizado_por)
                        values (:t, :ativa, :ambiente, 0, :em, :por)
                        on conflict (tipo) do update set ativa = excluded.ativa, ambiente = excluded.ambiente,
                            versao = configuracoes.integracao.versao + 1, atualizado_em = excluded.atualizado_em,
                            atualizado_por = excluded.atualizado_por
                        where configuracoes.integracao.versao = :versao
                        """)
                .param("t", i.tipo().name()).param("ativa", i.ativa()).param("ambiente", i.ambiente())
                .param("em", Timestamp.from(i.atualizadoEm())).param("por", i.atualizadoPor()).param("versao", i.versao())
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Integração " + i.tipo().nome(), null);
        }
        jdbc.sql("delete from configuracoes.integracao_valor where tipo = :t").param("t", i.tipo().name()).update();
        i.parametros().forEach((nome, valor) -> inserir(i.tipo(), nome, valor, false));
        i.segredos().forEach((nome, valor) -> inserir(i.tipo(), nome, valor, true));
        return buscar(i.tipo()).orElseThrow();
    }

    private void inserir(TipoIntegracao tipo, String nome, String valor, boolean segredo) {
        jdbc.sql("insert into configuracoes.integracao_valor (tipo, nome, valor, segredo) values (:t, :n, :v, :s)")
                .param("t", tipo.name()).param("n", nome).param("v", valor).param("s", segredo).update();
    }
}
