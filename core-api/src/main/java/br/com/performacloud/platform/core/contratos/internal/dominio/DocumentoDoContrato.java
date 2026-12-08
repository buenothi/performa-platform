package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * O PDF gerado para assinatura, congelado. {@code variaveis} e {@code hashSha256} provam exatamente que texto e que
 * dados foram assinados.
 *
 * @param chaveDoArquivo onde o PDF está guardado (armazenamento de documentos)
 * @param aceite         {@code null} enquanto ninguém aceitou
 */
public record DocumentoDoContrato(UUID id, UUID modeloVersaoId, Map<String, Object> variaveis, String hashSha256,
                                  String chaveDoArquivo, long tamanho, Instant geradoEm, String geradoPor,
                                  String provedorAssinatura, Aceite aceite) {

    public DocumentoDoContrato comAceite(Aceite a) {
        return new DocumentoDoContrato(id, modeloVersaoId, variaveis, hashSha256, chaveDoArquivo, tamanho, geradoEm,
                geradoPor, provedorAssinatura, a);
    }

    /**
     * Aceite simples (ADR-0007): quem aceitou, quando, de onde e sobre qual documento.
     *
     * @param hashConfirmado o hash que o cliente tinha na tela ao aceitar
     */
    public record Aceite(String usuarioId, Instant em, String ip, String userAgent, String hashConfirmado) {
    }
}
