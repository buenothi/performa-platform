package br.com.performacloud.platform.core.arquivos.internal.dominio;

import java.time.Instant;
import java.util.UUID;

/**
 * Entrada do índice: o arquivo de chave {@code chave} está no {@code destino}, que o conhece por {@code referencia}
 * (chave no S3, id no Drive ou no Dropbox). O {@code sha256} confere a cópia quando o arquivo muda de destino.
 */
public record RegistroDoArquivo(String chave, UUID tenantId, String tipoDeConteudo, long tamanho, String sha256,
                                String caminhoLegivel, Destino destino, String referencia, Instant criadoEm,
                                Instant movidoEm) {

    public RegistroDoArquivo movidoPara(Destino novo, String novaReferencia, Instant agora) {
        return new RegistroDoArquivo(chave, tenantId, tipoDeConteudo, tamanho, sha256, caminhoLegivel, novo,
                novaReferencia, criadoEm, agora);
    }
}
