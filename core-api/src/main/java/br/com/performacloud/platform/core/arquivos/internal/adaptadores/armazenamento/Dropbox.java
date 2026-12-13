package br.com.performacloud.platform.core.arquivos.internal.adaptadores.armazenamento;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import br.com.performacloud.platform.core.arquivos.internal.aplicacao.Armazenamento;
import br.com.performacloud.platform.core.arquivos.internal.dominio.Destino;
import br.com.performacloud.platform.core.arquivos.internal.dominio.DestinoIndisponivelException;

/**
 * Dropbox pela API HTTP v2, com um app próprio (app key, app secret) e refresh token de acesso offline. Os arquivos
 * vão para {@code pasta} (ex.: {@code /Performa}) mais o caminho legível; pastas que faltam o Dropbox cria sozinho.
 * A referência guardada é o id do arquivo ({@code id:...}), que continua valendo se alguém mover o arquivo.
 */
@Component
class Dropbox implements Armazenamento {

    private static final String SERVICO = "Dropbox";

    private final RestClient http;
    private final String urlApi;
    private final String urlConteudo;
    private final Http.Tokens tokens;

    Dropbox(@Value("${performa.arquivos.dropbox.url-api:https://api.dropboxapi.com}") String urlApi,
            @Value("${performa.arquivos.dropbox.url-conteudo:https://content.dropboxapi.com}") String urlConteudo,
            Clock clock) {
        this.http = Http.cliente();
        this.urlApi = urlApi.replaceAll("/+$", "");
        this.urlConteudo = urlConteudo.replaceAll("/+$", "");
        this.tokens = new Http.Tokens(SERVICO, this.urlApi + "/oauth2/token", http, clock);
    }

    @Override
    public Destino destino() {
        return Destino.DROPBOX;
    }

    @Override
    public String gravar(Conteudo arquivo, Map<String, String> c) {
        String raiz = c.getOrDefault("pasta", "").strip().replaceAll("/+$", "");
        if (!raiz.isEmpty() && !raiz.startsWith("/")) {
            raiz = "/" + raiz;
        }
        String caminho = raiz + "/" + String.join("/", arquivo.caminho());
        Map<String, Object> arg = new LinkedHashMap<>();
        arg.put("path", caminho);
        arg.put("mode", "add");
        arg.put("autorename", true);
        arg.put("mute", true);
        String cabecalho = Http.jsonAscii(arg);
        return executar(c, token -> {
            Map<String, Object> r = http.post().uri(urlConteudo + "/2/files/upload")
                    .headers(h -> {
                        h.setBearerAuth(token);
                        h.set("Dropbox-API-Arg", cabecalho);
                    })
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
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
        String cabecalho = Http.jsonAscii(Map.of("path", referencia));
        return executar(c, token -> http.post().uri(urlConteudo + "/2/files/download")
                .headers(h -> {
                    h.setBearerAuth(token);
                    h.set("Dropbox-API-Arg", cabecalho);
                })
                .retrieve().body(byte[].class));
    }

    @Override
    public void apagar(String referencia, Map<String, String> c) {
        executar(c, token -> http.post().uri(urlApi + "/2/files/delete_v2")
                .headers(h -> h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("path", referencia))
                .retrieve().toBodilessEntity());
    }

    private <T> T executar(Map<String, String> c, java.util.function.Function<String, T> acao) {
        String appKey = Http.exigir(SERVICO, c, "app_key");
        String secret = Http.exigir(SERVICO, c, "app_secret");
        String refresh = Http.exigir(SERVICO, c, "refresh_token");
        try {
            return Http.comToken(tokens, () -> acao.apply(tokens.acesso(appKey, secret, refresh)));
        } catch (RestClientResponseException e) {
            String corpo = e.getResponseBodyAsString();
            String motivo = e.getStatusCode().value() == 401 ? "o Dropbox recusou o acesso; gere outro refresh token"
                    : corpo.contains("insufficient_space") ? "a conta do Dropbox está sem espaço"
                    : corpo.contains("not_found") ? "arquivo ou pasta não encontrado"
                    : corpo.contains("missing_scope") ? "o app precisa das permissões files.content.write e files.content.read"
                    : Http.erro(e);
            throw new DestinoIndisponivelException(SERVICO + ": " + motivo, e);
        } catch (RestClientException e) {
            throw new DestinoIndisponivelException(SERVICO + ": " + e.getMessage(), e);
        }
    }
}
