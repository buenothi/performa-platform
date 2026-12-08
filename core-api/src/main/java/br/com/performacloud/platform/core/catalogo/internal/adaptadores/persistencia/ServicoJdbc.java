package br.com.performacloud.platform.core.catalogo.internal.adaptadores.persistencia;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.catalogo.internal.dominio.Servico;
import br.com.performacloud.platform.core.catalogo.internal.dominio.ServicoRepositorio;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Adaptador JDBC da porta {@link ServicoRepositorio}. */
@Repository
class ServicoJdbc implements ServicoRepositorio {

    private static final String SELECT = """
            select id, codigo, nome, descricao, cobranca, valor_mensal, valor_implantacao, ativo, ordem,
                   atualizado_em, atualizado_por, versao
              from catalogo.servico
            """;

    private final JdbcClient jdbc;

    ServicoJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Servico> listar(boolean soAtivos) {
        return jdbc.sql(SELECT + (soAtivos ? " where ativo" : "") + " order by ativo desc, ordem, lower(nome)")
                .query((rs, i) -> linha(rs)).list();
    }

    @Override
    public Optional<Servico> buscar(UUID id) {
        return jdbc.sql(SELECT + " where id = :id").param("id", id).query((rs, i) -> linha(rs)).optional();
    }

    @Override
    public boolean codigoEmUso(String codigo, UUID exceto) {
        return jdbc.sql("select count(*) from catalogo.servico where codigo = :c and (cast(:id as uuid) is null or id <> :id)")
                .param("c", codigo).param("id", exceto).query(Integer.class).single() > 0;
    }

    @Override
    public Servico salvar(Servico s, boolean novo) {
        String sql = novo ? """
                insert into catalogo.servico (id, codigo, nome, descricao, cobranca, valor_mensal, valor_implantacao,
                    ativo, ordem, criado_em, atualizado_em, atualizado_por, versao)
                values (:id, :codigo, :nome, :descricao, :cobranca, :mensal, :implantacao, :ativo, :ordem, :em, :em, :por, 0)
                """ : """
                update catalogo.servico set codigo = :codigo, nome = :nome, descricao = :descricao, cobranca = :cobranca,
                    valor_mensal = :mensal, valor_implantacao = :implantacao, ativo = :ativo, ordem = :ordem,
                    atualizado_em = :em, atualizado_por = :por, versao = versao + 1
                 where id = :id and versao = :versao
                """;
        int linhas = jdbc.sql(sql)
                .param("id", s.id()).param("codigo", s.codigo()).param("nome", s.nome()).param("descricao", s.descricao())
                .param("cobranca", s.cobranca().name()).param("mensal", s.valorMensal())
                .param("implantacao", s.valorImplantacao()).param("ativo", s.ativo()).param("ordem", s.ordem())
                .param("em", Timestamp.from(s.atualizadoEm())).param("por", s.atualizadoPor()).param("versao", s.versao())
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Serviço", s.id());
        }
        return buscar(s.id()).orElseThrow();
    }

    private static Servico linha(ResultSet rs) throws SQLException {
        return new Servico(rs.getObject("id", UUID.class),
                new Servico.Dados(rs.getString("codigo"), rs.getString("nome"), rs.getString("descricao"),
                        Servico.Cobranca.valueOf(rs.getString("cobranca")), rs.getBigDecimal("valor_mensal"),
                        rs.getBigDecimal("valor_implantacao"), rs.getBoolean("ativo"), rs.getInt("ordem")),
                rs.getTimestamp("atualizado_em").toInstant(), rs.getString("atualizado_por"), rs.getLong("versao"));
    }
}
