package br.com.performacloud.platform.core.contratos.internal.aplicacao;

import java.util.Optional;
import java.util.UUID;

/**
 * Porta para guardar os PDFs. Começa no próprio banco; quando o MinIO/S3 entrar, só o adaptador muda.
 */
public interface ArquivoDeDocumentos {

    void guardar(UUID tenantId, String chave, String tipoDeConteudo, byte[] conteudo);

    Optional<byte[]> ler(String chave);
}
