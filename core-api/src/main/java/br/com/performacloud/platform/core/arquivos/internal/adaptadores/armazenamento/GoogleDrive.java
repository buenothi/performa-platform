package br.com.performacloud.platform.core.arquivos.internal.adaptadores.armazenamento;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import br.com.performacloud.platform.core.arquivos.internal.aplicacao.Armazenamento;
import br.com.performacloud.platform.core.arquivos.internal.dominio.Destino;
import br.com.performacloud.platform.core.arquivos.internal.dominio.DestinoIndisponivelException;

/**
 * Google Drive pela API REST v3, com OAuth de um usuário (client ID, client secret e refresh token com o escopo
 * {@code https://www.googleapis.com/auth/drive}). Os arquivos vão para a pasta {@code pasta_id}, em subpastas
 * criadas conforme o caminho legível (ex.: Contratos / Empresa X / CT-2026-0001.pdf). Funciona também com pasta de
 * drive compartilhado. Apagar manda para a lixeira (dá para recuperar por 30 dias).
 */
@Component
class GoogleDrive implements Armazenamento {

    private static final String SERVICO = "Google Drive";
    private static final String PASTA = "application/vnd.google-apps.folder";

    private final RestClient http;
    private final String urlApi;
    private final Http.Tokens tokens;
    /** pasta-mãe + nome → id da subpasta, para não procurar a mesma pasta a cada arquivo. */
    private final Map<String, String> pastas = new ConcurrentHashMap<>();

    GoogleDrive(@Value("${performa.arquivos.google-drive.url-api:https://www.googleapis.com}") String urlApi,
                @Value("${performa.arquivos.google-drive.url-token:https://oauth2.googleapis.com/token}") String urlToken,
                Clock clock) {
        this.http = Http.cliente();
        this.urlApi = urlApi.replaceAll("/+$", "");
        this.tokens = new Http.Tokens(SERVICO, urlToken, http, clock);
    }

    @Override
    public Destino destino() {
        return Destino.GOOGLE_DRIVE;
    }

    @Override
    public String gravar(Conteudo arquivo, Map<String, String> c) {
        return executar(c, token -> {
            String pai = Http.exigir(SERVICO, c, "pasta_id");
            List<String> caminho = arquivo.caminho();
            for (String nome : caminho.subList(0, caminho.size() - 1)) {
                pai = pasta(token, pai, nome);
            }
            Map<String, Object> metadados = new LinkedHashMap<>();
            metadados.put("name", caminho.get(caminho.size() - 1));
            metadados.put("parents", List.of(pai));
            metadados.put("mimeType", arquivo.tipoDeConteudo());
            metadados.put("appProperties", Map.of("performaChave", limitar(arquivo.chave())));
            // Upload "resumable": serve para qualquer tamanho (o "multipart" para em 5 MB).
            ResponseEntity<Void> inicio = http.post()
                    .uri(urlApi + "/upload/drive/v3/files?uploadType=resumable&supportsAllDrives=true&fields=id")
                    .headers(h -> {
                        h.setBearerAuth(token);
                        h.set("X-Upload-Content-Type", arquivo.tipoDeConteudo());
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(metadados)
                    .retrieve().toBodilessEntity();
            String sessao = inicio.getHeaders().getFirst(HttpHeaders.LOCATION);
            if (sessao == null) {
                throw new DestinoIndisponivelException(SERVICO + ": o upload não começou (sem endereço de sessão)");
            }
            Map<String, Object> r = http.put().uri(java.net.URI.create(sessao))
                    .contentType(MediaType.parseMediaType(arquivo.tipoDeConteudo()))
                    .body(arquivo.bytes())
                    .retrieve().body(Http.MAPA);
            if (r == null || r.get("id") == null) {
                throw new DestinoIndisponivelException(SERVICO + ": o upload terminou sem o id do arquivo");
            }
            return r.get("id").toString();
        });
    }

    @Override
    public byte[] ler(String referencia, Map<String, String> c) {
        return executar(c, token -> http.get()
                .uri(urlApi + "/drive/v3/files/{id}?alt=media&supportsAllDrives=true", referencia)
                .headers(h -> h.setBearerAuth(token))
                .retrieve().body(byte[].class));
    }

    @Override
    public void apagar(String referencia, Map<String, String> c) {
        executar(c, token -> http.patch()
                .uri(urlApi + "/drive/v3/files/{id}?supportsAllDrives=true", referencia)
                .headers(h -> h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("trashed", true))
                .retrieve().toBodilessEntity());
    }

    private String pasta(String token, String pai, String nome) {
        String chave = pai + '/' + nome;
        String id = pastas.get(chave);
        if (id != null) {
            return id;
        }
        String q = "name = '" + nome.replace("\\", "\\\\").replace("'", "\\'") + "' and '" + pai
                + "' in parents and mimeType = '" + PASTA + "' and trashed = false";
        Map<String, Object> busca = http.get()
                .uri(urlApi + "/drive/v3/files?q={q}&fields=files(id)&pageSize=1&supportsAllDrives=true"
                        + "&includeItemsFromAllDrives=true", q)
                .headers(h -> h.setBearerAuth(token))
                .retrieve().body(Http.MAPA);
        if (busca != null && busca.get("files") instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof Map<?, ?> f) {
            id = String.valueOf(f.get("id"));
        } else {
            Map<String, Object> nova = http.post()
                    .uri(urlApi + "/drive/v3/files?supportsAllDrives=true&fields=id")
                    .headers(h -> h.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("name", nome, "mimeType", PASTA, "parents", List.of(pai)))
                    .retrieve().body(Http.MAPA);
            if (nova == null || nova.get("id") == null) {
                throw new DestinoIndisponivelException(SERVICO + ": não deu para criar a pasta " + nome);
            }
            id = nova.get("id").toString();
        }
        if (pastas.size() > 5000) {
            pastas.clear();
        }
        pastas.put(chave, id);
        return id;
    }

    private <T> T executar(Map<String, String> c, java.util.function.Function<String, T> acao) {
        String clientId = Http.exigir(SERVICO, c, "client_id");
        String secret = Http.exigir(SERVICO, c, "client_secret");
        String refresh = Http.exigir(SERVICO, c, "refresh_token");
        try {
            return Http.comToken(tokens, () -> acao.apply(tokens.acesso(clientId, secret, refresh)));
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            String motivo = switch (status) {
                case 401 -> "o Google recusou o acesso; gere outro refresh token";
                case 403 -> "sem permissão na pasta (ou o escopo do token não é o do Drive inteiro)";
                case 404 -> "pasta ou arquivo não encontrado (confira o ID da pasta e se a conta tem acesso)";
                default -> Http.erro(e);
            };
            // Uma pasta em cache pode ter sido apagada no Drive: na próxima tentativa procura de novo.
            pastas.clear();
            throw new DestinoIndisponivelException(SERVICO + ": " + motivo, e);
        } catch (RestClientException e) {
            throw new DestinoIndisponivelException(SERVICO + ": " + e.getMessage(), e);
        }
    }

    private static String limitar(String s) {
        // appProperties aceita até 124 bytes somando chave e valor.
        return s.length() > 100 ? s.substring(s.length() - 100) : s;
    }
}
