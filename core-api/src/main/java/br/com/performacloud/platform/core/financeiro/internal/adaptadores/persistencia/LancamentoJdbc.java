package br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia;

import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.data;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.enumeracao;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.instante;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.ts;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.uuid;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.financeiro.internal.dominio.Lado;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Lancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.LancamentoRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Movimento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.OrigemDoLancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Partida;

@Repository
class LancamentoJdbc implements LancamentoRepositorio {

    private static final String SELECT = """
            select l.id, l.numero, l.data, l.historico, l.documento, l.origem, l.origem_id, l.estorno_de,
                   l.estornado_por, l.criado_em, l.criado_por
              from financeiro.lancamento l
            """;

    private final JdbcClient jdbc;

    LancamentoJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Lancamento salvar(Lancamento l) {
        jdbc.sql("""
                insert into financeiro.lancamento (id, data, historico, documento, origem, origem_id, estorno_de,
                    criado_em, criado_por)
                values (:id, :data, :historico, :documento, :origem, :origemId, :estornoDe, :em, :por)
                """).param("id", l.id()).param("data", data(l.data())).param("historico", l.historico())
                .param("documento", l.documento()).param("origem", l.origem().name()).param("origemId", l.origemId())
                .param("estornoDe", l.estornoDe()).param("em", ts(l.criadoEm())).param("por", l.criadoPor())
                .update();
        int ordem = 1;
        for (Partida p : l.partidas()) {
            jdbc.sql("""
                    insert into financeiro.partida (lancamento_id, ordem, conta_id, tipo, valor)
                    values (:l, :o, :c, :t, :v)
                    """).param("l", l.id()).param("o", ordem++).param("c", p.contaId()).param("t", p.lado().name())
                    .param("v", p.valor()).update();
        }
        return buscar(l.id()).orElseThrow();
    }

    @Override
    public Optional<Lancamento> buscar(UUID id) {
        List<Lancamento> l = comPartidas(jdbc.sql(SELECT + " where l.id = :id").param("id", id)
                .query((rs, i) -> cabecalho(rs)).list());
        return l.stream().findFirst();
    }

    @Override
    public void marcarEstornado(UUID id, UUID estornoId) {
        jdbc.sql("update financeiro.lancamento set estornado_por = :e where id = :id").param("e", estornoId)
                .param("id", id).update();
    }

    @Override
    public List<Lancamento> listar(Filtro f) {
        return comPartidas(jdbc.sql(SELECT + """
                 where (cast(:de as date) is null or l.data >= :de)
                   and (cast(:ate as date) is null or l.data <= :ate)
                   and (cast(:origem as varchar) is null or l.origem = :origem)
                   and (cast(:conta as uuid) is null or exists (select 1 from financeiro.partida p
                        where p.lancamento_id = l.id and p.conta_id = :conta))
                   and (cast(:busca as varchar) is null or lower(l.historico) like :busca
                        or lower(coalesce(l.documento, '')) like :busca or cast(l.numero as varchar) = :numero)
                 order by l.data desc, l.numero desc
                 limit :limite
                """).param("de", data(f.de())).param("ate", data(f.ate()))
                .param("origem", f.origem() == null ? null : f.origem().name()).param("conta", f.contaId())
                .param("busca", Sql.like(f.busca())).param("numero", f.busca()).param("limite", f.limite())
                .query((rs, i) -> cabecalho(rs)).list());
    }

    @Override
    public List<Lancamento> queTocam(Collection<UUID> contaIds, LocalDate de, LocalDate ate) {
        if (contaIds.isEmpty()) {
            return List.of();
        }
        return comPartidas(jdbc.sql(SELECT + """
                 where l.data between :de and :ate
                   and exists (select 1 from financeiro.partida p where p.lancamento_id = l.id and p.conta_id in (:contas))
                 order by l.data, l.numero
                """).param("de", data(de)).param("ate", data(ate)).param("contas", contaIds)
                .query((rs, i) -> cabecalho(rs)).list());
    }

    @Override
    public Map<UUID, Movimento> movimentos(LocalDate de, LocalDate ate) {
        return movimentos(de, ate, false);
    }

    @Override
    public Map<UUID, Movimento> movimentosSemEncerramento(LocalDate de, LocalDate ate) {
        return movimentos(de, ate, true);
    }

    private Map<UUID, Movimento> movimentos(LocalDate de, LocalDate ate, boolean semEncerramento) {
        Map<UUID, Movimento> m = new HashMap<>();
        jdbc.sql("""
                select p.conta_id,
                       coalesce(sum(p.valor) filter (where p.tipo = 'D'), 0) as debitos,
                       coalesce(sum(p.valor) filter (where p.tipo = 'C'), 0) as creditos
                  from financeiro.partida p
                  join financeiro.lancamento l on l.id = p.lancamento_id
                 where (cast(:de as date) is null or l.data >= :de)
                   and (cast(:ate as date) is null or l.data <= :ate)
                   and (not :sem or (l.origem <> 'ENCERRAMENTO' and not exists (select 1 from financeiro.lancamento o
                        where o.id = l.estorno_de and o.origem = 'ENCERRAMENTO')))
                 group by p.conta_id
                """).param("de", data(de)).param("ate", data(ate)).param("sem", semEncerramento).query(rs -> {
                    m.put(uuid(rs, "conta_id"), new Movimento(rs.getBigDecimal("debitos").setScale(2),
                            rs.getBigDecimal("creditos").setScale(2)));
                });
        return m;
    }

    @Override
    public boolean contaTemPartidas(UUID contaId) {
        return jdbc.sql("select exists (select 1 from financeiro.partida where conta_id = :c)").param("c", contaId)
                .query(Boolean.class).single();
    }

    private record Cabecalho(UUID id, long numero, LocalDate data, String historico, String documento,
                             OrigemDoLancamento origem, UUID origemId, UUID estornoDe, UUID estornadoPor,
                             java.time.Instant criadoEm, String criadoPor) {
    }

    private static Cabecalho cabecalho(ResultSet rs) throws SQLException {
        return new Cabecalho(uuid(rs, "id"), rs.getLong("numero"), data(rs, "data"), rs.getString("historico"),
                rs.getString("documento"), enumeracao(OrigemDoLancamento.class, rs, "origem"), uuid(rs, "origem_id"),
                uuid(rs, "estorno_de"), uuid(rs, "estornado_por"), instante(rs, "criado_em"),
                rs.getString("criado_por"));
    }

    private List<Lancamento> comPartidas(List<Cabecalho> cabecalhos) {
        if (cabecalhos.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<Partida>> partidas = new LinkedHashMap<>();
        List<UUID> ids = cabecalhos.stream().map(Cabecalho::id).toList();
        for (int i = 0; i < ids.size(); i += 5000) {
            jdbc.sql("""
                    select lancamento_id, conta_id, tipo, valor from financeiro.partida
                     where lancamento_id in (:ids) order by lancamento_id, ordem
                    """).param("ids", ids.subList(i, Math.min(ids.size(), i + 5000))).query(rs -> {
                        BigDecimal valor = rs.getBigDecimal("valor");
                        partidas.computeIfAbsent(uuid(rs, "lancamento_id"), k -> new ArrayList<>())
                                .add(new Partida(uuid(rs, "conta_id"), Lado.valueOf(rs.getString("tipo")), valor));
                    });
        }
        return cabecalhos.stream().map(c -> new Lancamento(c.id(), c.numero(), c.data(), c.historico(),
                c.documento(), c.origem(), c.origemId(), c.estornoDe(), c.estornadoPor(),
                partidas.getOrDefault(c.id(), List.of()), c.criadoEm(), c.criadoPor())).toList();
    }
}
