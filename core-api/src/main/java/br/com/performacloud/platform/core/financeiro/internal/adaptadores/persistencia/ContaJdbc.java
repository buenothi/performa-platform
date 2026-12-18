package br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia;

import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.enumeracao;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.instante;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.nome;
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
import br.com.performacloud.platform.core.financeiro.internal.dominio.AtividadeDoFluxo;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ClasseDre;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Conta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ContaRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.GrupoContabil;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Natureza;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PapelDaConta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.TipoDeConta;

@Repository
class ContaJdbc implements ContaRepositorio {

    private static final String SELECT = """
            select id, codigo, nome, grupo, tipo, natureza, conta_pai_id, papel, disponibilidade, classe_dre,
                   atividade_fluxo, descricao, ativa, criado_em, atualizado_em, atualizado_por, versao
              from financeiro.conta
            """;

    private final JdbcClient jdbc;

    ContaJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Conta> listar() {
        return jdbc.sql(SELECT).query((rs, i) -> conta(rs)).list();
    }

    @Override
    public Optional<Conta> buscar(UUID id) {
        return jdbc.sql(SELECT + " where id = :id").param("id", id).query((rs, i) -> conta(rs)).optional();
    }

    @Override
    public Optional<Conta> porPapel(PapelDaConta papel) {
        return jdbc.sql(SELECT + " where papel = :papel").param("papel", papel.name()).query((rs, i) -> conta(rs))
                .optional();
    }

    @Override
    public boolean existeCodigo(String codigo) {
        return jdbc.sql("select count(*) from financeiro.conta where codigo = :c").param("c", codigo)
                .query(Long.class).single() > 0;
    }

    @Override
    public Conta salvar(Conta c, boolean nova) {
        String sql = nova ? """
                insert into financeiro.conta (id, codigo, nome, grupo, tipo, natureza, conta_pai_id, papel,
                    disponibilidade, classe_dre, atividade_fluxo, descricao, ativa, criado_em, criado_por,
                    atualizado_em, atualizado_por, versao)
                values (:id, :codigo, :nome, :grupo, :tipo, :natureza, :pai, :papel, :disp, :dre, :fluxo, :descricao,
                    :ativa, :criadoEm, :por, :em, :por, 0)
                """ : """
                update financeiro.conta set nome = :nome, papel = :papel, disponibilidade = :disp, classe_dre = :dre,
                    atividade_fluxo = :fluxo, descricao = :descricao, ativa = :ativa, atualizado_em = :em,
                    atualizado_por = :por, versao = versao + 1
                 where id = :id and versao = :versao
                """;
        int linhas = jdbc.sql(sql).param("id", c.id()).param("codigo", c.codigo()).param("nome", c.nome())
                .param("grupo", c.grupo().name()).param("tipo", c.tipo().name()).param("natureza", c.natureza().name())
                .param("pai", c.contaPaiId()).param("papel", nome(c.papel())).param("disp", c.disponibilidade())
                .param("dre", nome(c.classeDre())).param("fluxo", nome(c.atividadeFluxo()))
                .param("descricao", c.descricao()).param("ativa", c.ativa()).param("criadoEm", ts(c.criadoEm()))
                .param("em", ts(c.atualizadoEm())).param("por", c.atualizadoPor()).param("versao", c.versao())
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Conta", c.id());
        }
        return buscar(c.id()).orElseThrow();
    }

    @Override
    public void excluir(UUID id) {
        jdbc.sql("delete from financeiro.conta where id = :id").param("id", id).update();
    }

    private static Conta conta(ResultSet rs) throws SQLException {
        return new Conta(uuid(rs, "id"), rs.getString("codigo"), rs.getString("nome"),
                enumeracao(GrupoContabil.class, rs, "grupo"), enumeracao(TipoDeConta.class, rs, "tipo"),
                enumeracao(Natureza.class, rs, "natureza"), uuid(rs, "conta_pai_id"),
                enumeracao(PapelDaConta.class, rs, "papel"), rs.getBoolean("disponibilidade"),
                enumeracao(ClasseDre.class, rs, "classe_dre"), enumeracao(AtividadeDoFluxo.class, rs, "atividade_fluxo"),
                rs.getString("descricao"), rs.getBoolean("ativa"), instante(rs, "criado_em"),
                instante(rs, "atualizado_em"), rs.getString("atualizado_por"), rs.getLong("versao"));
    }
}
