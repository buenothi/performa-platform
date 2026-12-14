package br.com.performacloud.platform.core.arquivos.internal.aplicacao;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import br.com.performacloud.platform.core.arquivos.internal.dominio.Destino;

/**
 * Porta de um destino de arquivos (banco, S3/MinIO, Google Drive, Dropbox). Recebe as credenciais a cada chamada, já
 * decifradas, para que trocar a chave em Configurações valha na hora.
 */
public interface Armazenamento {

    Destino destino();

    /** @return a referência com que o destino acha o arquivo depois (chave no S3, id no Drive ou no Dropbox) */
    String gravar(Conteudo arquivo, Map<String, String> credenciais);

    byte[] ler(String referencia, Map<String, String> credenciais);

    void apagar(String referencia, Map<String, String> credenciais);

    /**
     * @param caminho pastas e, por último, o nome do arquivo, já limpos (ver {@code CaminhoLegivel})
     */
    record Conteudo(UUID tenantId, String chave, List<String> caminho, String tipoDeConteudo, byte[] bytes) {
    }
}
