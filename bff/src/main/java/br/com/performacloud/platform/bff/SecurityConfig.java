package br.com.performacloud.platform.bff;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    @Bean
    SecurityFilterChain bffSecurityFilterChain(HttpSecurity http,
            @Value("${performa.bff.end-session-uri}") String endSessionUri,
            @Value("${performa.bff.captura-publica:false}") boolean capturaPublica) throws Exception {
        SpaLogoutSuccessHandler logout = new SpaLogoutSuccessHandler(endSessionUri);

        http.authorizeHttpRequests(authorize -> {
                    authorize.requestMatchers("/actuator/health/**", "/error", RotaWebConfig.PAGINA_ACESSO_NEGADO)
                            .permitAll();
                    if (capturaPublica) {
                        // Smart Cloud: a página de captura de leads (link da bio e dos anúncios) abre sem login.
                        authorize.requestMatchers(HttpMethod.GET, RotaPublicaConfig.PAGINAS_PUBLICAS).permitAll()
                                .requestMatchers(HttpMethod.POST, RotaPublicaConfig.API_PUBLICA).permitAll();
                    }
                    authorize.anyRequest().authenticated();
                })
                // Login recusado (por exemplo, usuário de cliente no Service Manager) vai para uma página explicativa,
                // e não para a tela de login genérica do Spring Security.
                .oauth2Login(login -> login
                        .loginPage("/oauth2/authorization/performa")
                        .defaultSuccessUrl("/", false)
                        .failureUrl(RotaWebConfig.PAGINA_ACESSO_NEGADO))
                .logout(l -> l.logoutSuccessHandler(logout))
                // Chamadas de API sem sessão recebem 401 (o SPA decide redirecionar); páginas vão para o login.
                .exceptionHandling(e -> e.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        PathPatternRequestMatcher.pathPattern("/api/**"))
                        .defaultAuthenticationEntryPointFor(
                                new LoginUrlAuthenticationEntryPoint("/oauth2/authorization/performa"),
                                AnyRequestMatcher.INSTANCE))
                // Cookie XSRF-TOKEN legível pelo Angular, que devolve no header X-XSRF-TOKEN.
                // O formulário público não tem sessão para proteger; sem isso, o primeiro envio pediria o cookie XSRF.
                .csrf(csrf -> csrf.spa().ignoringRequestMatchers(
                        PathPatternRequestMatcher.pathPattern(HttpMethod.POST, RotaPublicaConfig.API_PUBLICA)));
        return http.build();
    }
}
