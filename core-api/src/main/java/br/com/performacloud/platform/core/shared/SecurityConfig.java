package br.com.performacloud.platform.core.shared;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

    @Bean
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, JwtAuthenticationConverter jwtAuthenticationConverter)
            throws Exception {
        http.authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health/**").permitAll()
                        // Formulários públicos (captura de leads): o BFF do Smart Cloud repassa sem token. Cada
                        // controlador sob /api/v1/publico cuida do próprio abuso (limite de envios, campo isca).
                        .requestMatchers(HttpMethod.POST, "/api/v1/publico/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(rs -> rs.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // API só atende o BFF com bearer token; sem sessão nem cookie, CSRF não se aplica.
                .csrf(csrf -> csrf.disable())
                .addFilterAfter(new TenantContextFilter(), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /** {@code roles} do token viram {@code ROLE_x} e são expandidos nas permissões de {@link Permissoes}. */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities());
        return converter;
    }

    static Converter<Jwt, Collection<GrantedAuthority>> authorities() {
        return jwt -> {
            List<String> papeis = jwt.hasClaim("roles") ? jwt.getClaimAsStringList("roles") : List.of();
            List<GrantedAuthority> authorities = new ArrayList<>();
            papeis.forEach(p -> authorities.add(new SimpleGrantedAuthority("ROLE_" + p)));
            Permissoes.de(papeis).forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
            return authorities;
        };
    }
}
