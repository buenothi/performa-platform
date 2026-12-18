package br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia;

import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.data;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.enumeracao;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.instante;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.ts;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.uuid;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Despesa;
import br.com.performacloud.platform.core.financeiro.internal.dominio.DespesaRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaDespesa;

@Repository
class DespesaJdbc implements DespesaRepositorio {

    private static final String SELECT = """
            select id, descricao, fornecedor, documento, conta_id, competencia, vencimento, valor, status, paga_em,
                   conta_pagamento_id, observacoes, lancamento_registro_id, lancamento_pagamento_id, criado_em,
                   criado_por, atualizado_em, atualizado_por, versao
              from financeiro.despesa
            """;

    private final JdbcClient jdbc;

    DespesaJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Despesa salvar(Despesa d, boolean nova) {
        String sql = nova ? """
                insert into financeiro.despesa (id, descricao, fornecedor, documento, conta_id, competencia, vencimento,
                    valor, status, paga_em, conta_pagamento_id, observacoes, lancamento_registro_id,
                    lancamento_pagamento_id, criado_em, criado_por, atualizado_em, atualizado_por, versao)
                values (:id, :descricao, :fornecedor, :documento, :conta, :competencia, :vencimento, :valor, :status,
                    :paga, :pagamento, :obs, :registro, :lancPagamento, :criadoEm, :criadoPor, :em, :por, 0)
                """ : """
                update financeiro.despesa set status = :status, paga_em = :paga, conta_pagamento_id = :pagamento,
                    lancamento_registro_id = :registro, lancamento_pagamento_id = :lancPagamento, atualizado_em = :em,
                    atualizado_por = :por, versao = versao + 1
                 where id = :id and versao = :versao
                """;
        int linhas = jdbc.sql(sql).param("id", d.id()).param("descricao", d.descricao())
                .param("fornecedor", d.fornecedor()).param("documento", d.documento()).param("conta", d.contaId())
                .param("competencia", data(d.competencia())).param("vencimento", data(d.vencimento()))
                .param("valor", d.valor()).param("status", d.status().name()).param("paga", data(d.pagaEm()))
                .param("pagamento", d.contaPagamentoId()).param("obs", d.observacoes())
                .param("registro", d.lancamentoRegistroId()).param("lancPagamento", d.lancamentoPagamentoId())
                .param("criadoEm", ts(d.criadoEm())).param("criadoPor", d.criadoPor())
                .param("em", ts(d.atualizadoEm())).param("por", d.atualizadoPor()).param("versao", d.versao())
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Despesa", d.id());
        }
        return buscar(d.id()).orElseThrow();
    }

    @Override
    public Optional<Despesa> buscar(UUID id) {
        return jdbc.sql(SELECT + " where id = :id").param("id", id).query((rs, i) -> despesa(rs)).optional();
    }

    @Override
    public List<Despesa> listar(Filtro f) {
        return jdbc.sql(SELECT + """
                 where (cast(:status as varchar) is null or status = :status)
                   and (cast(:de as date) is null or vencimento >= :de)
                   and (cast(:ate as date) is null or vencimento <= :ate)
                 order by vencimento desc, criado_em desc
                 limit :limite
                """).param("status", f.status() == null ? null : f.status().name()).param("de", data(f.de()))
                .param("ate", data(f.ate())).param("limite", f.limite()).query((rs, i) -> despesa(rs)).list();
    }

    private static Despesa despesa(ResultSet rs) throws SQLException {
        return new Despesa(uuid(rs, "id"), rs.getString("descricao"), rs.getString("fornecedor"),
                rs.getString("documento"), uuid(rs, "conta_id"), data(rs, "competencia"), data(rs, "vencimento"),
                rs.getBigDecimal("valor"), enumeracao(StatusDaDespesa.class, rs, "status"), data(rs, "paga_em"),
                uuid(rs, "conta_pagamento_id"), rs.getString("observacoes"), uuid(rs, "lancamento_registro_id"),
                uuid(rs, "lancamento_pagamento_id"), instante(rs, "criado_em"), rs.getString("criado_por"),
                instante(rs, "atualizado_em"), rs.getString("atualizado_por"), rs.getLong("versao"));
    }
}
