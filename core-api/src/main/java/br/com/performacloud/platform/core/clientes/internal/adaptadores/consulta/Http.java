package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import java.time.Duration;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.ConsultaException;

/** Utilitários comuns aos provedores: cliente HTTP com prazo curto e leitura tolerante do JSON. */
final class Http {

    private static final ParameterizedTypeReference<Map<String, Object>> MAPA = new ParameterizedTypeReference<>() {
    };

    private Http() {
    }

    static RestClient cliente(String baseUrl) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(3));
        fabrica.setReadTimeout(Duration.ofSeconds(6));
        return RestClient.builder().baseUrl(baseUrl).requestFactory(fabrica)
                .defaultHeader("Accept", "application/json")
                .defaultHeader("User-Agent", "performa-platform").build();
    }

    /** GET que devolve o JSON como mapa. 404/400 viram "não encontrado"; o resto (429, 5xx, prazo) vira falha. */
    static Map<String, Object> buscar(RestClient cliente, String caminho, String valor, String oQue) {
        try {
            Map<String, Object> r = cliente.get().uri(caminho, valor).retrieve().body(MAPA);
            if (r == null) {
                throw new ConsultaException(true, oQue + " não encontrado");
            }
            return r;
        } catch (HttpClientErrorException.NotFound | HttpClientErrorException.BadRequest e) {
            throw new ConsultaException(true, oQue + " não encontrado");
        } catch (RestClientException e) {
            throw new ConsultaException(false, "A consulta de " + oQue + " não respondeu agora.");
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> objeto(Map<String, Object> r, String chave) {
        return r.get(chave) instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    static String texto(Map<String, Object> r, String chave) {
        Object v = r.get(chave);
        if (v == null) {
            return null;
        }
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    static String digitos(String s) {
        if (s == null) {
            return null;
        }
        String d = s.replaceAll("\\D", "");
        return d.isEmpty() ? null : d;
    }
}
