package br.com.performacloud.platform.core.arquivos;

import java.util.Optional;
import java.util.UUID;

/**
 * Guarda e lê arquivos no destino configurado. Quem chama não sabe (nem precisa saber) se o arquivo foi para o banco,
 * um bucket S3 ou uma pasta do Drive: só guarda a {@code chave}.
 */
public interface Arquivos {

    /**
     * Guarda um arquivo novo no destino atual. Se o destino falhar (credencial errada, serviço fora do ar), guarda no
     * banco e registra o motivo no log: o arquivo não se perde e a migração o leva depois.
     *
     * @param tenantId       empresa dona do arquivo (isolamento por tenant)
     * @param chave          identificador único e estável, ex.: {@code contratos/<empresa>/<contrato>/<doc>.pdf}
     * @param caminhoLegivel pastas e nome para pessoas, usado no Drive e no Dropbox, ex.:
     *                       {@code Contratos/Empresa X/CT-2026-0001.pdf}; {@code null} usa a chave
     */
    void guardar(UUID tenantId, String chave, String caminhoLegivel, String tipoDeConteudo, byte[] conteudo);

    /** Conteúdo do arquivo, lido do destino onde ele está. Vazio se a chave não existe (ou é de outra empresa). */
    Optional<byte[]> ler(String chave);
}
