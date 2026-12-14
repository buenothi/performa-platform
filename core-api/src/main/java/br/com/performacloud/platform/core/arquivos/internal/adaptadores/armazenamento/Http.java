package br.com.performacloud.platform.core.arquivos.internal.adaptadores.armazenamento;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import br.com.performacloud.platform.core.arquivos.internal.dominio.DestinoIndisponivelException;

/** Peças comuns ao Google Drive e ao Dropbox: cliente HTTP, JSON simples e token de acesso a partir do refresh token. */
final class Http {

    static final ParameterizedTypeReference<Map<String, Object>> MAPA = new ParameterizedTypeReference<>() {
    };

    private Http() {
    }

    static RestClient cliente() {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(Duration.ofSeconds(60));
        return RestClient.builder().requestFactory(fabrica).build();
    }

    /**
     * JSON de um objeto de textos, só com ASCII (caracteres fora dele viram {@code \\uXXXX}). O Dropbox exige isso no
     * cabeçalho {@code Dropbox-API-Arg}, e "Contratos/Associação São José" tem acento.
     */
    static String jsonAscii(Map<String, Object> valores) {
        StringBuilder sb = new StringBuilder("{");
        valores.forEach((k, v) -> {
            if (sb.length() > 1) {
                sb.append(',');
            }
            texto(sb, k);
            sb.append(':');
            if (v instanceof String s) {
                texto(sb, s);
            } else {
                sb.append(v);
            }
        });
        return sb.append('}').toString();
    }

    private static void texto(StringBuilder sb, String s) {
        sb.append('"');
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                default -> {
                    if (ch < 0x20 || ch > 0x7e) {
                        sb.append(String.format("\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
                }
            }
        }
        sb.append('"');
    }

    static String exigir(String servico, Map<String, String> c, String campo) {
        String v = c.get(campo);
        if (v == null || v.isBlank()) {
            throw new DestinoIndisponivelException(servico + ": falta " + campo + " em Configurações > Integrações");
        }
        return v.strip();
    }

    /** Texto da resposta de erro, curto, para a mensagem que vai à tela. */
    static String erro(RestClientResponseException e) {
        String corpo = e.getResponseBodyAsString();
        corpo = corpo == null ? "" : corpo.replaceAll("\\s+", " ").strip();
        return "HTTP " + e.getStatusCode().value() + (corpo.isEmpty() ? "" : " " + (corpo.length() > 200 ? corpo.substring(0, 200) : corpo));
    }

    /** Tokens de acesso OAuth guardados até perto de expirar, por credencial. */
    static final class Tokens {

        private record Token(String valor, Instant expira) {
        }

        private final String servico;
        private final String urlToken;
        private final RestClient http;
        private final Clock clock;
        private final Map<String, Token> cache = new ConcurrentHashMap<>();

        Tokens(String servico, String urlToken, RestClient http, Clock clock) {
            this.servico = servico;
            this.urlToken = urlToken;
            this.http = http;
            this.clock = clock;
        }

        String acesso(String clientId, String clientSecret, String refreshToken) {
            String chave = clientId + '\n' + refreshToken.hashCode() + '\n' + clientSecret.hashCode();
            Token t = cache.get(chave);
            if (t != null && t.expira().isAfter(clock.instant())) {
                return t.valor();
            }
            var form = new LinkedMultiValueMap<String, String>();
            form.add("grant_type", "refresh_token");
            form.add("refresh_token", refreshToken);
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);
            Map<String, Object> r;
            try {
                r = http.post().uri(urlToken).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                        .retrieve().body(MAPA);
            } catch (RestClientResponseException e) {
                String corpo = e.getResponseBodyAsString();
                String motivo = corpo.contains("invalid_grant")
                        ? "o refresh token foi revogado ou expirou; gere outro"
                        : corpo.contains("invalid_client") || corpo.contains("unauthorized_client")
                                ? "client ID ou client secret não conferem"
                                : erro(e);
                throw new DestinoIndisponivelException(servico + ": " + motivo, e);
            }
            if (r == null || r.get("access_token") == null) {
                throw new DestinoIndisponivelException(servico + ": o servidor não devolveu o token de acesso");
            }
            long segundos = r.get("expires_in") instanceof Number n ? n.longValue() : 3600;
            Token novo = new Token(r.get("access_token").toString(), clock.instant().plusSeconds(Math.max(30, segundos - 120)));
            if (cache.size() > 16) {
                cache.clear();
            }
            cache.put(chave, novo);
            return novo.valor();
        }

        void esquecer() {
            cache.clear();
        }
    }

    /** Executa e, se o token foi recusado (401), renova uma vez e tenta de novo. */
    static <T> T comToken(Tokens tokens, Supplier<T> acao) {
        try {
            return acao.get();
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 401) {
                tokens.esquecer();
                return acao.get();
            }
            throw e;
        }
    }
}
