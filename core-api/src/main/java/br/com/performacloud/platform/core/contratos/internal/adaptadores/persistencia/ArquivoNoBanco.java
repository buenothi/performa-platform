package br.com.performacloud.platform.core.contratos.internal.adaptadores.persistencia;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import br.com.performacloud.platform.core.contratos.internal.aplicacao.ArquivoDeDocumentos;

/**
 * PDFs guardados no Postgres ({@code contratos.arquivo}), com o mesmo isolamento por empresa das outras tabelas.
 * Serve enquanto o volume é pequeno; o adaptador de MinIO/S3 substitui este sem mudar a aplicação.
 */
@Component
class ArquivoNoBanco implements ArquivoDeDocumentos {

    private final JdbcClient jdbc;

    ArquivoNoBanco(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void guardar(UUID tenantId, String chave, String tipoDeConteudo, byte[] conteudo) {
        jdbc.sql("""
                        insert into contratos.arquivo (chave, tenant_id, tipo_conteudo, conteudo)
                        values (:chave, :tenant, :tipo, :conteudo)
                        """)
                .param("chave", chave)
                .param("tenant", tenantId)
                .param("tipo", tipoDeConteudo)
                .param("conteudo", conteudo)
                .update();
    }

    @Override
    public Optional<byte[]> ler(String chave) {
        return jdbc.sql("select conteudo from contratos.arquivo where chave = :chave")
                .param("chave", chave)
                .query((rs, n) -> rs.getBytes(1))
                .optional();
    }
}
