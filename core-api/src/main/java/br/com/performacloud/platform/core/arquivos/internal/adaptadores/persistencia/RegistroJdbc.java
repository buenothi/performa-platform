package br.com.performacloud.platform.core.arquivos.internal.adaptadores.persistencia;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.arquivos.internal.dominio.Destino;
import br.com.performacloud.platform.core.arquivos.internal.dominio.RegistroDoArquivo;
import br.com.performacloud.platform.core.arquivos.internal.dominio.RegistroRepositorio;

@Repository
class RegistroJdbc implements RegistroRepositorio {

    private static final String COLUNAS = """
            chave, tenant_id, tipo_conteudo, tamanho, sha256, caminho_legivel, destino, referencia, criado_em, movido_em
            """;

    private final JdbcClient jdbc;

    RegistroJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<RegistroDoArquivo> buscar(String chave) {
        return jdbc.sql("select " + COLUNAS + " from arquivos.arquivo where chave = :chave")
                .param("chave", chave)
                .query(RegistroJdbc::ler)
                .optional();
    }

    @Override
    public void inserir(RegistroDoArquivo r) {
        jdbc.sql("insert into arquivos.arquivo (" + COLUNAS + """
                        ) values (:chave, :tenant, :tipo, :tamanho, :sha, :caminho, :destino, :ref, :criado, :movido)
                        """)
                .param("chave", r.chave())
                .param("tenant", r.tenantId())
                .param("tipo", r.tipoDeConteudo())
                .param("tamanho", r.tamanho())
                .param("sha", r.sha256())
                .param("caminho", r.caminhoLegivel())
                .param("destino", r.destino().name())
                .param("ref", r.referencia())
                .param("criado", Timestamp.from(r.criadoEm()))
                .param("movido", r.movidoEm() == null ? null : Timestamp.from(r.movidoEm()))
                .update();
    }

    @Override
    public void atualizar(RegistroDoArquivo r) {
        jdbc.sql("update arquivos.arquivo set destino = :destino, referencia = :ref, movido_em = :movido where chave = :chave")
                .param("chave", r.chave())
                .param("destino", r.destino().name())
                .param("ref", r.referencia())
                .param("movido", r.movidoEm() == null ? null : Timestamp.from(r.movidoEm()))
                .update();
    }

    @Override
    public Map<Destino, Long> contarPorDestino() {
        Map<Destino, Long> m = new EnumMap<>(Destino.class);
        jdbc.sql("select destino, count(*) from arquivos.arquivo group by destino")
                .query((rs, n) -> m.put(Destino.valueOf(rs.getString(1)), rs.getLong(2)))
                .list();
        return m;
    }

    @Override
    public List<RegistroDoArquivo> foraDe(Destino destino, Collection<String> pular, int limite) {
        String filtro = pular.isEmpty() ? "" : " and chave not in (:pular)";
        var sql = jdbc.sql("select " + COLUNAS + " from arquivos.arquivo where destino <> :destino" + filtro
                        + " order by criado_em, chave limit :limite")
                .param("destino", destino.name())
                .param("limite", limite);
        if (!pular.isEmpty()) {
            sql = sql.param("pular", pular);
        }
        return sql.query(RegistroJdbc::ler).list();
    }

    private static RegistroDoArquivo ler(ResultSet rs, int n) throws SQLException {
        Timestamp movido = rs.getTimestamp("movido_em");
        return new RegistroDoArquivo(rs.getString("chave"), rs.getObject("tenant_id", java.util.UUID.class),
                rs.getString("tipo_conteudo"), rs.getLong("tamanho"), rs.getString("sha256"),
                rs.getString("caminho_legivel"), Destino.valueOf(rs.getString("destino")), rs.getString("referencia"),
                rs.getTimestamp("criado_em").toInstant(), movido == null ? null : movido.toInstant());
    }
}
