package br.com.performacloud.platform.core.arquivos.internal.adaptadores.persistencia;

import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import br.com.performacloud.platform.core.arquivos.internal.aplicacao.Armazenamento;
import br.com.performacloud.platform.core.arquivos.internal.dominio.Destino;
import br.com.performacloud.platform.core.arquivos.internal.dominio.DestinoIndisponivelException;

/** Destino padrão: o próprio Postgres ({@code arquivos.conteudo}), com o mesmo isolamento por empresa. */
@Component
class ConteudoNoBanco implements Armazenamento {

    private final JdbcClient jdbc;

    ConteudoNoBanco(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Destino destino() {
        return Destino.BANCO;
    }

    @Override
    public String gravar(Conteudo arquivo, Map<String, String> credenciais) {
        jdbc.sql("insert into arquivos.conteudo (chave, tenant_id, conteudo) values (:chave, :tenant, :conteudo)")
                .param("chave", arquivo.chave())
                .param("tenant", arquivo.tenantId())
                .param("conteudo", arquivo.bytes())
                .update();
        return arquivo.chave();
    }

    @Override
    public byte[] ler(String referencia, Map<String, String> credenciais) {
        return jdbc.sql("select conteudo from arquivos.conteudo where chave = :chave")
                .param("chave", referencia)
                .query((rs, n) -> rs.getBytes(1))
                .optional()
                .orElseThrow(() -> new DestinoIndisponivelException("O conteúdo de " + referencia + " não está no banco"));
    }

    @Override
    public void apagar(String referencia, Map<String, String> credenciais) {
        jdbc.sql("delete from arquivos.conteudo where chave = :chave").param("chave", referencia).update();
    }
}
