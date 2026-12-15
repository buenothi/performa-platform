package br.com.performacloud.platform.bff;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.web.servlet.function.RequestPredicates.POST;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * Formulários públicos (captura de leads do Smart Cloud): {@code POST /api/v1/publico/**} vai para a Core API sem
 * token e sem cookie, com o IP de quem enviou em {@value #IP_DO_CLIENTE} (a Core API limita os envios por IP).
 * Só fica aberto sem login quando {@code performa.bff.captura-publica=true} (ver {@link SecurityConfig}).
 */
@Configuration(proxyBeanMethods = false)
class RotaPublicaConfig {

    static final String API_PUBLICA = "/api/v1/publico/**";
    static final String IP_DO_CLIENTE = "X-Performa-Ip-Cliente";

    /** Página de captura do Smart Cloud e os arquivos do app que ela carrega (sem dados: é o mesmo pacote público). */
    static final String[] PAGINAS_PUBLICAS = {"/conhecer", "/conhecer/**", "/*.js", "/*.css", "/*.ico", "/*.png",
            "/*.svg", "/*.woff2", "/media/**"};

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    RouterFunction<ServerResponse> rotaPublica(@Value("${performa.bff.core-api-url:http://localhost:8080}") String coreApi) {
        return route("core-api-publico")
                .route(POST(API_PUBLICA), http())
                .before(uri(coreApi))
                .before(RotaPublicaConfig::soOQuePrecisa)
                .build();
    }

    /**
     * O IP vem do {@code CF-Connecting-IP} do Cloudflare Tunnel (que o Cloudflare sempre reescreve, ao contrário do
     * X-Forwarded-For, em que o primeiro valor pode vir do próprio navegador) ou, sem ele, do {@code getRemoteAddr()}.
     * O valor que o navegador mandar em {@value #IP_DO_CLIENTE} é trocado. Cookie e Authorization não seguem: a rota
     * é pública e a Core API não deve ver a sessão de quem por acaso esteja logado.
     */
    static ServerRequest soOQuePrecisa(ServerRequest request) {
        String cloudflare = request.headers().firstHeader("CF-Connecting-IP");
        String ip = cloudflare != null && !cloudflare.isBlank() ? cloudflare.strip()
                : request.servletRequest().getRemoteAddr();
        return ServerRequest.from(request).headers(h -> {
            h.remove(HttpHeaders.COOKIE);
            h.remove(HttpHeaders.AUTHORIZATION);
            h.set(IP_DO_CLIENTE, ip);
        }).build();
    }
}
