package br.com.performacloud.platform.auth.config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.Customizer;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    /** Endpoints OAuth2/OIDC (authorize, token, jwks, userinfo, discovery). */
    @Bean
    @Order(1)
    SecurityFilterChain authorizationServerSecurityFilterChain(HttpSecurity http) throws Exception {
        http.oauth2AuthorizationServer(authorizationServer -> {
                    http.securityMatcher(authorizationServer.getEndpointsMatcher());
                    authorizationServer.oidc(Customizer.withDefaults());
                })
                .authorizeHttpRequests(authorize -> authorize.anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions.defaultAuthenticationEntryPointFor(
                        new LoginUrlAuthenticationEntryPoint("/login"),
                        new MediaTypeRequestMatcher(MediaType.TEXT_HTML)));
        return http.build();
    }

    /**
     * API de gestão de usuários do time (Configurações &gt; Usuários do Service Manager). Recebe o access token que o
     * BFF repassa e só aceita administrador do tenant operador. A exceção é a lista de nomes do time, que qualquer
     * pessoa do time lê (para escolher responsável).
     */
    @Bean
    @Order(2)
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, JWKSource<SecurityContext> jwkSource,
                                               AuthProperties properties) throws Exception {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSource(jwkSource).build();
        JwtAuthenticationConverter conversor = new JwtAuthenticationConverter();
        conversor.setJwtGrantedAuthoritiesConverter(SecurityConfig::authoritiesDoToken);
        http.securityMatcher("/api/**")
                .authorizeHttpRequests(authorize -> authorize
                        // Nomes do time (responsável de lead, de tarefa): qualquer pessoa do time pode ler.
                        .requestMatchers(HttpMethod.GET, "/api/v1/usuarios/time").hasAuthority("TENANT_TYPE_OPERADOR")
                        .anyRequest()
                        .access(AuthorizationManagers.allOf(
                                AuthorityAuthorizationManager.hasAuthority("TENANT_TYPE_OPERADOR"),
                                AuthorityAuthorizationManager.hasRole("PERFORMA_ADMIN"))))
                .oauth2ResourceServer(rs -> rs.jwt(jwt -> jwt.decoder(validandoIssuer(decoder, properties))
                        .jwtAuthenticationConverter(conversor)))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable()); // só bearer token, sem cookie
        return http.build();
    }

    /** Só aceita tokens emitidos por este Auth Server (mesmo issuer). */
    private static JwtDecoder validandoIssuer(NimbusJwtDecoder decoder, AuthProperties properties) {
        if (properties.issuer() != null && !properties.issuer().isBlank()) {
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        }
        return decoder;
    }

    private static Collection<GrantedAuthority> authoritiesDoToken(Jwt jwt) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        String tipo = jwt.getClaimAsString("tenant_type");
        if (tipo != null) {
            authorities.add(new SimpleGrantedAuthority("TENANT_TYPE_" + tipo));
        }
        List<String> papeis = jwt.getClaimAsStringList("roles");
        if (papeis != null) {
            papeis.forEach(p -> authorities.add(new SimpleGrantedAuthority("ROLE_" + p)));
        }
        return authorities;
    }

    /** Tela de login própria (marca Performa), link de convite e endpoints operacionais. */
    @Bean
    @Order(3)
    SecurityFilterChain defaultSecurityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/", "/login", "/convite/**", "/css/**", "/img/**", "/actuator/health/**", "/error").permitAll()
                        .anyRequest().authenticated())
                .formLogin(form -> form.loginPage("/login").usernameParameter("email").passwordParameter("senha"));
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        // Argon2id por padrão para senhas novas; aceita os demais formatos com prefixo {id}.
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    RegisteredClientRepository registeredClientRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcRegisteredClientRepository(jdbcTemplate);
    }

    @Bean
    OAuth2AuthorizationService authorizationService(JdbcTemplate jdbcTemplate, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationService(jdbcTemplate, clients);
    }

    @Bean
    OAuth2AuthorizationConsentService authorizationConsentService(JdbcTemplate jdbcTemplate, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationConsentService(jdbcTemplate, clients);
    }

    @Bean
    AuthorizationServerSettings authorizationServerSettings(AuthProperties properties) {
        AuthorizationServerSettings.Builder builder = AuthorizationServerSettings.builder();
        if (properties.issuer() != null && !properties.issuer().isBlank()) {
            builder.issuer(properties.issuer());
        }
        return builder.build();
    }
}
