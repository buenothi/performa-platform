package br.com.performacloud.platform.core.arquivos.internal.adaptadores.armazenamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import br.com.performacloud.platform.core.S3Falso;
import br.com.performacloud.platform.core.ServidorHttpFalso;
import br.com.performacloud.platform.core.ServidorHttpFalso.Resposta;
import br.com.performacloud.platform.core.arquivos.internal.aplicacao.Armazenamento.Conteudo;
import br.com.performacloud.platform.core.arquivos.internal.dominio.DestinoIndisponivelException;

/** Os três destinos externos contra servidores falsos: o que mandam, o que guardam como referência e os erros. */
class ArmazenamentosExternosTest {

    private static final byte[] PDF = "%PDF-1.7 contrato".getBytes(StandardCharsets.UTF_8);
    private static final Conteudo ARQUIVO = new Conteudo(UUID.randomUUID(), "contratos/e/c/d.pdf",
            List.of("Contratos", "Associação São José", "PC-2026-0001 - 1a2b3c4d.pdf"), "application/pdf", PDF);

    @Test
    void s3CompativelGravaLeEApagaComPrefixo() throws Exception {
        try (S3Falso s3 = new S3Falso()) {
            Map<String, String> c = Map.of("url_endpoint", s3.url(), "regiao", "us-east-1", "bucket", "performa",
                    "prefixo", "/producao/", "access_key_id", "minio", "secret_access_key", "minio-secret");
            ArmazenamentoS3 a = new ArmazenamentoS3();

            String ref = a.gravar(ARQUIVO, c);

            assertThat(ref).isEqualTo("producao/contratos/e/c/d.pdf");
            assertThat(s3.objetos).containsKey("performa/producao/contratos/e/c/d.pdf");
            assertThat(s3.objetos.get("performa/producao/contratos/e/c/d.pdf")).isEqualTo(PDF);
            assertThat(a.ler(ref, c)).isEqualTo(PDF);
            assertThat(s3.servidor.requisicoes.get(0).cabecalho("Authorization")).contains("Credential=minio/");

            a.apagar(ref, c);
            assertThat(s3.objetos).isEmpty();
            assertThatThrownBy(() -> a.ler(ref, c)).isInstanceOf(DestinoIndisponivelException.class)
                    .hasMessageContaining("não está mais no bucket");
        }
    }

    @Test
    void dropboxUsaRefreshTokenEPastaComAcentoEscapado() throws Exception {
        AtomicInteger tokens = new AtomicInteger();
        try (ServidorHttpFalso dropbox = new ServidorHttpFalso(r -> switch (r.caminho()) {
            case "/oauth2/token" -> {
                tokens.incrementAndGet();
                yield Resposta.json("{\"access_token\":\"sl.acesso\",\"expires_in\":14400}");
            }
            case "/2/files/upload" -> Resposta.json("{\"id\":\"id:abc123\",\"path_display\":\"/x\"}");
            case "/2/files/download" -> Resposta.bytes(PDF);
            case "/2/files/delete_v2" -> Resposta.json("{\"metadata\":{}}");
            default -> Resposta.status(404);
        })) {
            Dropbox d = new Dropbox(dropbox.url(), dropbox.url(), Clock.systemUTC());
            Map<String, String> c = Map.of("pasta", "Performa/", "app_key", "chave", "app_secret", "segredo",
                    "refresh_token", "refresh");

            assertThat(d.gravar(ARQUIVO, c)).isEqualTo("id:abc123");
            assertThat(d.ler("id:abc123", c)).isEqualTo(PDF);
            d.apagar("id:abc123", c);

            assertThat(tokens).hasValue(1); // o token de acesso é reaproveitado
            var token = dropbox.requisicoes.get(0);
            assertThat(token.texto()).contains("grant_type=refresh_token", "refresh_token=refresh", "client_id=chave");
            var upload = dropbox.requisicoes.get(1);
            assertThat(upload.cabecalho("Authorization")).isEqualTo("Bearer sl.acesso");
            assertThat(upload.cabecalho("Dropbox-API-Arg"))
                    .isEqualTo("{\"path\":\"/Performa/Contratos/Associa\\u00e7\\u00e3o S\\u00e3o Jos\\u00e9/PC-2026-0001 - 1a2b3c4d.pdf\","
                            + "\"mode\":\"add\",\"autorename\":true,\"mute\":true}");
            assertThat(upload.corpo()).isEqualTo(PDF);
            assertThat(dropbox.requisicoes.get(2).cabecalho("Dropbox-API-Arg")).isEqualTo("{\"path\":\"id:abc123\"}");
            assertThat(dropbox.requisicoes.get(3).texto()).contains("\"path\":\"id:abc123\"");

            dropbox.trocar(r -> Resposta.erro(400, "{\"error\":\"invalid_grant\"}"));
            Dropbox semToken = new Dropbox(dropbox.url(), dropbox.url(), Clock.systemUTC());
            assertThatThrownBy(() -> semToken.ler("id:abc123", c)).isInstanceOf(DestinoIndisponivelException.class)
                    .hasMessage("Dropbox: o refresh token foi revogado ou expirou; gere outro");
        }
    }

    @Test
    void googleDriveCriaAsPastasUmaVezEEnviaPorUploadRetomavel() throws Exception {
        AtomicInteger pastas = new AtomicInteger();
        try (ServidorHttpFalso google = new ServidorHttpFalso(null)) {
            google.trocar(r -> {
                String q = r.query() == null ? "" : r.query();
                if (r.caminho().equals("/token")) {
                    return Resposta.json("{\"access_token\":\"ya29.acesso\",\"expires_in\":3599}");
                }
                if (r.metodo().equals("GET") && r.caminho().equals("/drive/v3/files")) {
                    // "Contratos" já existe; a pasta da empresa, não.
                    return Resposta.json(q.contains("Contratos") ? "{\"files\":[{\"id\":\"pasta-contratos\"}]}" : "{\"files\":[]}");
                }
                if (r.metodo().equals("POST") && r.caminho().equals("/drive/v3/files")) {
                    pastas.incrementAndGet();
                    return Resposta.json("{\"id\":\"pasta-empresa\"}");
                }
                if (r.caminho().equals("/upload/drive/v3/files")) {
                    return new Resposta(200, Map.of("Location", google.url() + "/sessao/1"), new byte[0]);
                }
                if (r.caminho().equals("/sessao/1")) {
                    return Resposta.json("{\"id\":\"arquivo-1\"}");
                }
                if (r.metodo().equals("GET") && r.caminho().equals("/drive/v3/files/arquivo-1")) {
                    return Resposta.bytes(PDF);
                }
                if (r.metodo().equals("PATCH")) {
                    return Resposta.json("{}");
                }
                return Resposta.status(404);
            });
            GoogleDrive g = new GoogleDrive(google.url(), google.url() + "/token", Clock.systemUTC());
            Map<String, String> c = Map.of("pasta_id", "raiz", "client_id", "cid", "client_secret", "cs",
                    "refresh_token", "rt");

            assertThat(g.gravar(ARQUIVO, c)).isEqualTo("arquivo-1");
            assertThat(g.gravar(ARQUIVO, c)).isEqualTo("arquivo-1");
            assertThat(pastas).hasValue(1); // a segunda vez usa as pastas do cache
            assertThat(g.ler("arquivo-1", c)).isEqualTo(PDF);
            g.apagar("arquivo-1", c);

            var inicio = google.requisicoes.stream().filter(r -> r.caminho().startsWith("/upload")).findFirst().orElseThrow();
            assertThat(inicio.query()).contains("uploadType=resumable", "supportsAllDrives=true");
            assertThat(inicio.texto()).contains("\"name\":\"PC-2026-0001 - 1a2b3c4d.pdf\"", "\"parents\":[\"pasta-empresa\"]");
            var criarPasta = google.requisicoes.stream().filter(r -> r.metodo().equals("POST") && r.caminho().equals("/drive/v3/files"))
                    .findFirst().orElseThrow();
            assertThat(criarPasta.texto()).contains("Associação São José", "pasta-contratos");
            var sessao = google.requisicoes.stream().filter(r -> r.caminho().equals("/sessao/1")).findFirst().orElseThrow();
            assertThat(sessao.metodo()).isEqualTo("PUT");
            assertThat(sessao.corpo()).isEqualTo(PDF);
            var lixeira = google.requisicoes.stream().filter(r -> r.metodo().equals("PATCH")).findFirst().orElseThrow();
            assertThat(lixeira.texto()).contains("\"trashed\":true");

            google.trocar(r -> r.caminho().equals("/token") ? Resposta.json("{\"access_token\":\"x\",\"expires_in\":3599}")
                    : Resposta.erro(404, "{\"error\":{\"code\":404}}"));
            assertThatThrownBy(() -> g.ler("sumiu", c)).isInstanceOf(DestinoIndisponivelException.class)
                    .hasMessageStartingWith("Google Drive: pasta ou arquivo não encontrado");
        }
    }
}
