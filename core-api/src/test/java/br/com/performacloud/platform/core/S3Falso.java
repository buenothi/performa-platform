package br.com.performacloud.platform.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Um bucket S3 em memória, com caminho no estilo MinIO ({@code /bucket/chave}). */
public final class S3Falso implements AutoCloseable {

    public final Map<String, byte[]> objetos = new ConcurrentHashMap<>();
    public final ServidorHttpFalso servidor;
    private volatile boolean foraDoAr;

    public S3Falso() throws IOException {
        servidor = new ServidorHttpFalso(r -> {
            if (foraDoAr) {
                return ServidorHttpFalso.Resposta.status(503);
            }
            String chave = r.caminho().substring(1); // bucket/chave
            return switch (r.metodo()) {
                case "PUT" -> {
                    objetos.put(chave, decodificar(r));
                    yield new ServidorHttpFalso.Resposta(200, Map.of("ETag", "\"x\""), new byte[0]);
                }
                case "GET" -> objetos.containsKey(chave) ? ServidorHttpFalso.Resposta.bytes(objetos.get(chave))
                        : new ServidorHttpFalso.Resposta(404, Map.of("Content-Type", "application/xml"),
                                "<Error><Code>NoSuchKey</Code><Message>nao tem</Message></Error>".getBytes(StandardCharsets.UTF_8));
                case "DELETE" -> {
                    objetos.remove(chave);
                    yield ServidorHttpFalso.Resposta.status(204);
                }
                default -> ServidorHttpFalso.Resposta.status(405);
            };
        });
    }

    public void foraDoAr(boolean sim) {
        foraDoAr = sim;
    }

    public String url() {
        return servidor.url();
    }

    /** O SDK pode mandar o corpo em "aws-chunked" (assinado por pedaço) quando a conexão é HTTP. */
    private static byte[] decodificar(ServidorHttpFalso.Requisicao r) {
        String codificacao = r.cabecalho("Content-Encoding");
        if (r.cabecalho("x-amz-decoded-content-length") == null && (codificacao == null || !codificacao.contains("aws-chunked"))) {
            return r.corpo();
        }
        byte[] b = r.corpo();
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        int i = 0;
        while (i < b.length) {
            int fim = i;
            while (!(b[fim] == '\r' && b[fim + 1] == '\n')) {
                fim++;
            }
            String linha = new String(b, i, fim - i, StandardCharsets.US_ASCII);
            int tamanho = Integer.parseInt(linha.split(";")[0].trim(), 16);
            i = fim + 2;
            if (tamanho == 0) {
                break;
            }
            saida.write(b, i, tamanho);
            i += tamanho + 2;
        }
        return saida.toByteArray();
    }

    @Override
    public void close() {
        servidor.close();
    }
}
