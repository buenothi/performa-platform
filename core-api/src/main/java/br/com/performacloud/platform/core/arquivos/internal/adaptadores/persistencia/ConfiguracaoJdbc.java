package br.com.performacloud.platform.core.arquivos.internal.adaptadores.persistencia;

import java.sql.Timestamp;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.arquivos.internal.dominio.ConfiguracaoDoArmazenamento;
import br.com.performacloud.platform.core.arquivos.internal.dominio.ConfiguracaoRepositorio;
import br.com.performacloud.platform.core.arquivos.internal.dominio.Destino;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

@Repository
class ConfiguracaoJdbc implements ConfiguracaoRepositorio {

    private final JdbcClient jdbc;

    ConfiguracaoJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ConfiguracaoDoArmazenamento> buscar() {
        return jdbc.sql("select destino, versao, atualizado_em, atualizado_por from arquivos.configuracao where id = 1")
                .query((rs, n) -> new ConfiguracaoDoArmazenamento(Destino.valueOf(rs.getString(1)), rs.getLong(2),
                        rs.getTimestamp(3).toInstant(), rs.getString(4)))
                .optional();
    }

    @Override
    public ConfiguracaoDoArmazenamento salvar(ConfiguracaoDoArmazenamento c) {
        // Primeira gravação fica na versão 0 (a mesma que a tela viu no padrão); as seguintes sobem uma a uma, só se
        // ninguém salvou no meio.
        int linhas = jdbc.sql("""
                        insert into arquivos.configuracao (id, destino, versao, atualizado_em, atualizado_por)
                        values (1, :destino, 0, :em, :por)
                        on conflict (id) do update
                           set destino = excluded.destino, versao = arquivos.configuracao.versao + 1,
                               atualizado_em = excluded.atualizado_em, atualizado_por = excluded.atualizado_por
                         where arquivos.configuracao.versao = :versao
                        """)
                .param("destino", c.destino().name())
                .param("em", Timestamp.from(c.atualizadoEm()))
                .param("por", c.atualizadoPor())
                .param("versao", c.versao())
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Armazenamento", null);
        }
        return buscar().orElseThrow();
    }
}
