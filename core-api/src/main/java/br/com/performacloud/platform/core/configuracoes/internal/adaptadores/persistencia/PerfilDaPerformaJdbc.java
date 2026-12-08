package br.com.performacloud.platform.core.configuracoes.internal.adaptadores.persistencia;

import java.sql.Timestamp;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.configuracoes.internal.dominio.PerfilDaPerforma;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.PerfilDaPerformaRepositorio;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Adaptador JDBC: a tabela tem uma linha só (id = 1). */
@Repository
class PerfilDaPerformaJdbc implements PerfilDaPerformaRepositorio {

    private final JdbcClient jdbc;

    PerfilDaPerformaJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<PerfilDaPerforma> buscar() {
        return jdbc.sql("""
                        select razao_social, nome_fantasia, cnpj, endereco, email, telefone, site,
                               versao, atualizado_em, atualizado_por
                          from configuracoes.dados_performa where id = 1
                        """)
                .query((rs, i) -> new PerfilDaPerforma(
                        new PerfilDaPerforma.Dados(rs.getString("razao_social"), rs.getString("nome_fantasia"),
                                rs.getString("cnpj"), rs.getString("endereco"), rs.getString("email"),
                                rs.getString("telefone"), rs.getString("site")),
                        rs.getLong("versao"),
                        rs.getTimestamp("atualizado_em").toInstant(),
                        rs.getString("atualizado_por")))
                .optional();
    }

    @Override
    public PerfilDaPerforma salvar(PerfilDaPerforma p) {
        int linhas = jdbc.sql("""
                        insert into configuracoes.dados_performa
                            (id, razao_social, nome_fantasia, cnpj, endereco, email, telefone, site,
                             versao, atualizado_em, atualizado_por)
                        values (1, :razao, :fantasia, :cnpj, :endereco, :email, :telefone, :site, 0, :em, :por)
                        on conflict (id) do update set
                            razao_social = excluded.razao_social, nome_fantasia = excluded.nome_fantasia,
                            cnpj = excluded.cnpj, endereco = excluded.endereco, email = excluded.email,
                            telefone = excluded.telefone, site = excluded.site,
                            versao = configuracoes.dados_performa.versao + 1,
                            atualizado_em = excluded.atualizado_em, atualizado_por = excluded.atualizado_por
                        where configuracoes.dados_performa.versao = :versao
                        """)
                .param("razao", p.razaoSocial())
                .param("fantasia", p.nomeFantasia())
                .param("cnpj", p.cnpj())
                .param("endereco", p.endereco())
                .param("email", p.email())
                .param("telefone", p.telefone())
                .param("site", p.site())
                .param("em", Timestamp.from(p.atualizadoEm()))
                .param("por", p.atualizadoPor())
                .param("versao", p.versao())
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Dados da Performa", null);
        }
        return buscar().orElseThrow();
    }
}
