package br.com.performacloud.platform.core.agenda.internal.adaptadores.provedores;

import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.performacloud.platform.core.agenda.internal.aplicacao.ClienteDeAgenda.Tokens;
import br.com.performacloud.platform.core.agenda.internal.dominio.AgendaException;
import br.com.performacloud.platform.core.agenda.internal.dominio.AgendaException.Motivo;

/**
 * O que os adaptadores de agenda com OAuth 2.0 têm em comum: pedir tokens (formulário) e ler a API (JSON com Bearer),
 * transformando as respostas de erro em {@link AgendaException}. Token recusado vira {@code RECONECTAR}; o resto,
 * {@code INDISPONIVEL}.
 */
abstract class ClienteOAuthHttp {

    static final ParameterizedTypeReference<Map<String, Object>> MAPA = new ParameterizedTypeReference<>() {
    };
    /** Páginas de eventos por consulta (de até 250 eventos cada). */
    static final int PAGINAS = 8;

    final RestClient http;
    final Clock clock;
    private final String nome;

    ClienteOAuthHttp(String nome, Clock clock) {
        // HttpClient do JDK: lê o corpo das respostas 401 (o HttpURLConnection não lê em POST) e segue o proxy da JVM.
        HttpClient cliente = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).proxy(ProxySelector.getDefault()).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(cliente);
        fabrica.setReadTimeout(Duration.ofSeconds(12));
        this.http = RestClient.builder().requestFactory(fabrica).build();
        this.clock = clock;
        this.nome = nome;
    }

    /** POST no endpoint de token. {@code invalid_grant} (refresh token revogado ou vencido) vira RECONECTAR. */
    Tokens pedirToken(String url, MultiValueMap<String, String> formulario) {
        Map<String, Object> r;
        try {
            r = http.post().uri(URI.create(url))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(formulario)
                    .retrieve()
                    .body(MAPA);
        } catch (RestClientResponseException e) {
            String corpo = e.getResponseBodyAsString();
            if (corpo.contains("invalid_grant")) {
                throw new AgendaException(Motivo.RECONECTAR,
                        nome + " não aceita mais o acesso que você deu. Conecte de novo.", e);
            }
            if (corpo.contains("invalid_client") || corpo.contains("unauthorized_client")) {
                throw new AgendaException(Motivo.NAO_CONFIGURADA, nome
                        + " recusou o app da Performa. Confira o ID e a chave em Configurações > Integrações.", e);
            }
            throw indisponivel(e);
        } catch (RestClientException e) {
            throw indisponivel(e);
        }
        if (r == null || texto(r, "access_token") == null) {
            throw new AgendaException(Motivo.INDISPONIVEL, nome + " não devolveu o acesso. Tente de novo.");
        }
        Object expiraEm = r.get("expires_in");
        long segundos = expiraEm instanceof Number n ? n.longValue()
                : expiraEm != null ? Long.parseLong(expiraEm.toString()) : 3600;
        return new Tokens(texto(r, "access_token"), texto(r, "refresh_token"), Instant.now(clock).plusSeconds(segundos),
                texto(r, "scope"));
    }

    /** GET com Bearer. 401 vira RECONECTAR (o serviço renova o token e tenta uma vez mais). */
    Map<String, Object> ler(URI uri, String accessToken, Consumer<HttpHeaders> cabecalhos) {
        try {
            Map<String, Object> r = http.get().uri(uri)
                    .headers(h -> {
                        h.setBearerAuth(accessToken);
                        h.setAccept(List.of(MediaType.APPLICATION_JSON));
                        cabecalhos.accept(h);
                    })
                    .retrieve()
                    .body(MAPA);
            return r == null ? Map.of() : r;
        } catch (HttpClientErrorException.Unauthorized e) {
            throw new AgendaException(Motivo.RECONECTAR, nome + " não aceita mais o acesso que você deu. Conecte de novo.", e);
        } catch (HttpClientErrorException.Forbidden e) {
            throw new AgendaException(Motivo.RECONECTAR,
                    nome + " não deu permissão para ler a agenda. Conecte de novo e aceite o acesso à agenda.", e);
        } catch (RestClientException e) {
            throw indisponivel(e);
        }
    }

    private AgendaException indisponivel(Exception e) {
        return new AgendaException(Motivo.INDISPONIVEL, nome + " não respondeu agora. Tente de novo em instantes.", e);
    }

    /**
     * Monta a URL com cada valor codificado por inteiro ({@code /}, {@code :} e espaço viram {@code %2F}, {@code %3A} e
     * {@code %20}), como os provedores esperam no {@code redirect_uri} e no {@code scope}.
     */
    static String comParametros(UriComponentsBuilder base, Map<String, String> parametros) {
        parametros.keySet().forEach(k -> base.queryParam(k, "{" + k + "}"));
        return base.encode().buildAndExpand(parametros).toUriString();
    }

    static String texto(Map<String, Object> m, String chave) {
        if (m == null) {
            return null;
        }
        Object v = m.get(chave);
        if (v == null) {
            return null;
        }
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> mapa(Map<String, Object> m, String chave) {
        Object v = m == null ? null : m.get(chave);
        return v instanceof Map<?, ?> x ? (Map<String, Object>) x : null;
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> lista(Map<String, Object> m, String chave) {
        Object v = m == null ? null : m.get(chave);
        return v instanceof List<?> x ? (List<Map<String, Object>>) x : List.of();
    }
}
