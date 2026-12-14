package br.com.performacloud.platform.core.arquivos.internal.adaptadores.armazenamento;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import br.com.performacloud.platform.core.arquivos.internal.aplicacao.Armazenamento;
import br.com.performacloud.platform.core.arquivos.internal.dominio.Destino;
import br.com.performacloud.platform.core.arquivos.internal.dominio.DestinoIndisponivelException;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * S3 da AWS ou qualquer compatível (MinIO, Cloudflare R2, Wasabi, object storage da Hostinger). Com endereço
 * informado, usa o estilo de caminho ({@code https://minio/bucket/chave}), que é o que o MinIO espera.
 * Credenciais: {@code url_endpoint} (opcional), {@code regiao}, {@code bucket}, {@code prefixo} (opcional),
 * {@code access_key_id}, {@code secret_access_key}.
 */
@Component
class ArmazenamentoS3 implements Armazenamento {

    /** Um cliente por conjunto de credenciais; trocar a chave em Configurações cria outro. */
    private final Map<Map<String, String>, S3Client> clientes = new ConcurrentHashMap<>();

    @Override
    public Destino destino() {
        return Destino.S3;
    }

    @Override
    public String gravar(Conteudo arquivo, Map<String, String> c) {
        String chave = prefixo(c) + arquivo.chave();
        return executar(() -> {
            cliente(c).putObject(b -> b.bucket(bucket(c)).key(chave).contentType(arquivo.tipoDeConteudo())
                            .contentLength((long) arquivo.bytes().length),
                    RequestBody.fromBytes(arquivo.bytes()));
            return chave;
        });
    }

    @Override
    public byte[] ler(String referencia, Map<String, String> c) {
        return executar(() -> cliente(c).getObjectAsBytes(b -> b.bucket(bucket(c)).key(referencia)).asByteArray());
    }

    @Override
    public void apagar(String referencia, Map<String, String> c) {
        executar(() -> cliente(c).deleteObject(b -> b.bucket(bucket(c)).key(referencia)));
    }

    private S3Client cliente(Map<String, String> c) {
        if (clientes.size() > 8) {
            clientes.values().forEach(S3Client::close);
            clientes.clear();
        }
        return clientes.computeIfAbsent(Map.copyOf(c), ArmazenamentoS3::novoCliente);
    }

    static S3Client novoCliente(Map<String, String> c) {
        var b = S3Client.builder()
                .region(Region.of(c.getOrDefault("regiao", "us-east-1")))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(exigir(c, "access_key_id"), exigir(c, "secret_access_key"))))
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(10))
                        .socketTimeout(Duration.ofSeconds(60)))
                // MinIO e outros compatíveis nem sempre entendem os checksums novos (CRC) que o SDK manda por padrão.
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED);
        String endpoint = c.get("url_endpoint");
        if (endpoint != null && !endpoint.isBlank()) {
            b.endpointOverride(URI.create(endpoint)).forcePathStyle(true);
        }
        return b.build();
    }

    private static String bucket(Map<String, String> c) {
        return exigir(c, "bucket");
    }

    private static String prefixo(Map<String, String> c) {
        String p = c.getOrDefault("prefixo", "").strip().replaceAll("^/+|/+$", "");
        return p.isEmpty() ? "" : p + "/";
    }

    private static String exigir(Map<String, String> c, String campo) {
        String v = c.get(campo);
        if (v == null || v.isBlank()) {
            throw new DestinoIndisponivelException("S3 / MinIO: falta " + campo + " em Configurações > Integrações");
        }
        return v;
    }

    private static <T> T executar(java.util.function.Supplier<T> acao) {
        try {
            return acao.get();
        } catch (NoSuchKeyException e) {
            throw new DestinoIndisponivelException("S3 / MinIO: o arquivo não está mais no bucket", e);
        } catch (S3Exception e) {
            String codigo = e.awsErrorDetails() == null ? null : e.awsErrorDetails().errorCode();
            String motivo = switch (codigo == null ? "" : codigo) {
                case "NoSuchBucket" -> "o bucket não existe";
                case "AccessDenied" -> "acesso negado (confira a política da chave)";
                case "InvalidAccessKeyId" -> "access key não reconhecida";
                case "SignatureDoesNotMatch" -> "secret key não confere";
                default -> (codigo == null ? "HTTP " + e.statusCode() : codigo);
            };
            throw new DestinoIndisponivelException("S3 / MinIO: " + motivo, e);
        } catch (SdkException e) {
            throw new DestinoIndisponivelException("S3 / MinIO: " + e.getMessage(), e);
        }
    }
}
