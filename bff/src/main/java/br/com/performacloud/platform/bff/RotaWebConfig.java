package br.com.performacloud.platform.bff;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.web.servlet.function.RequestPredicates.path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.servlet.function.RequestPredicate;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * Rota de tudo que não é API para o app Angular (nginx em produção, {@code ng serve} em desenvolvimento).
 *
 * <p>Fica em Java, e não no YAML, porque precisa de exceções: {@code /error} e as páginas do próprio BFF
 * não podem ir para o SPA. Sem isso, um 403 de CSRF (que o Tomcat encaminha para {@code /error}) voltaria
 * como {@code 200} com o {@code index.html} do Angular.
 */
@Configuration(proxyBeanMethods = false)
class RotaWebConfig {

    static final String PAGINA_ACESSO_NEGADO = "/acesso-negado.html";

    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    RouterFunction<ServerResponse> rotaWeb(@Value("${performa.bff.web-url}") String webUrl) {
        RequestPredicate doProprioBff = path("/error").or(path(PAGINA_ACESSO_NEGADO))
                .or(path("/api/**")).or(path("/actuator/**"))
                .or(path("/oauth2/**")).or(path("/login/**")).or(path("/logout"));
        return route("web")
                .route(path("/**").and(doProprioBff.negate()), http())
                .before(uri(webUrl))
                .build();
    }
}
