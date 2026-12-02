package br.com.performacloud.platform.auth.usuarios;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Representa o tenant ativo e os papéis como authorities simples ({@code TENANT_<uuid>},
 * {@code TENANT_TYPE_<tipo>}, {@code ROLE_<papel>}). Assim o principal guardado pelo Authorization
 * Server continua sendo um {@code User} padrão, que ele já sabe serializar.
 */
public final class TenantAuthorities {

    static final String TENANT_PREFIX = "TENANT_";
    static final String TENANT_TYPE_PREFIX = "TENANT_TYPE_";
    static final String ROLE_PREFIX = "ROLE_";

    private TenantAuthorities() {
    }

    public static List<GrantedAuthority> of(UUID tenantId, TipoTenant tipo, Collection<String> papeis) {
        var authorities = new java.util.ArrayList<GrantedAuthority>();
        authorities.add(new SimpleGrantedAuthority(TENANT_PREFIX + tenantId));
        authorities.add(new SimpleGrantedAuthority(TENANT_TYPE_PREFIX + tipo.name()));
        papeis.forEach(p -> authorities.add(new SimpleGrantedAuthority(ROLE_PREFIX + p)));
        return authorities;
    }

    public static Optional<UUID> tenantId(Collection<? extends GrantedAuthority> authorities) {
        return authorities.stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith(TENANT_PREFIX) && !a.startsWith(TENANT_TYPE_PREFIX))
                .map(a -> UUID.fromString(a.substring(TENANT_PREFIX.length())))
                .findFirst();
    }

    public static Optional<TipoTenant> tenantType(Collection<? extends GrantedAuthority> authorities) {
        return authorities.stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith(TENANT_TYPE_PREFIX))
                .map(a -> TipoTenant.valueOf(a.substring(TENANT_TYPE_PREFIX.length())))
                .findFirst();
    }

    /**
     * Papéis sem o prefixo {@code ROLE_}. Devolve {@link ArrayList} de propósito: a lista vira claim do token e
     * a autorização é gravada em JSON pelo {@code JdbcOAuth2AuthorizationService}; na leitura, o Jackson do
     * Spring Security só aceita tipos da lista permitida, e as listas imutáveis de {@code Stream.toList()} não estão nela.
     */
    public static List<String> roles(Collection<? extends GrantedAuthority> authorities) {
        return authorities.stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith(ROLE_PREFIX))
                .map(a -> a.substring(ROLE_PREFIX.length()))
                .sorted()
                .collect(Collectors.toCollection(ArrayList::new));
    }
}
