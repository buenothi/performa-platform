package br.com.performacloud.platform.core;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

import br.com.performacloud.platform.core.shared.Permissoes;
import br.com.performacloud.platform.core.shared.TipoTenant;

/** Tokens de teste com o mesmo mapeamento papel → authorities da aplicação (SecurityConfig). */
public final class TokensDeTeste {

    public static final UUID TENANT_PERFORMA = UUID.fromString("0193a7c2-0000-7000-8000-00000000beef");

    private TokensDeTeste() {
    }

    public static JwtRequestPostProcessor operador(String papel) {
        return token(TENANT_PERFORMA, TipoTenant.OPERADOR, papel, UUID.randomUUID().toString());
    }

    public static JwtRequestPostProcessor cliente(UUID tenant, String papel) {
        return token(tenant, TipoTenant.CLIENTE, papel, UUID.randomUUID().toString());
    }

    public static JwtRequestPostProcessor token(UUID tenant, TipoTenant tipo, String papel, String usuario) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + papel));
        Permissoes.de(List.of(papel)).forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
        return jwt().jwt(j -> j.subject(usuario)
                        .claim("tid", tenant.toString())
                        .claim("tenant_type", tipo.name())
                        .claim("roles", List.of(papel)))
                .authorities(authorities);
    }
}
