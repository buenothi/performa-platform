package br.com.performacloud.platform.auth.token;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.stereotype.Component;

import br.com.performacloud.platform.auth.usuarios.TenantAuthorities;
import br.com.performacloud.platform.auth.usuarios.TipoTenant;

/**
 * Coloca o contexto de tenant nos tokens: {@code tid}, {@code tenant_type} e {@code roles}.
 * Também barra o usuário que tenta entrar pela face errada: só OPERADOR no Service Manager,
 * só CLIENTE no Smart Cloud.
 */
@Component
public class PerformaTokenCustomizer implements OAuth2TokenCustomizer<JwtEncodingContext> {

    public static final String TENANT_TYPE_SETTING = "performa.tenant-type";

    @Override
    public void customize(JwtEncodingContext context) {
        boolean accessToken = OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType());
        boolean idToken = OidcParameterNames.ID_TOKEN.equals(context.getTokenType().getValue());
        if (!accessToken && !idToken) {
            return;
        }
        Authentication principal = context.getPrincipal();
        UUID tenantId = TenantAuthorities.tenantId(principal.getAuthorities()).orElse(null);
        if (tenantId == null) {
            // client_credentials: o "usuário" é o próprio cliente; sem contexto de tenant.
            return;
        }
        TipoTenant tipo = TenantAuthorities.tenantType(principal.getAuthorities()).orElseThrow();

        Object exigido = context.getRegisteredClient().getClientSettings().getSetting(TENANT_TYPE_SETTING);
        if (exigido != null && !exigido.toString().equals(tipo.name())) {
            throw new OAuth2AuthenticationException(new OAuth2Error(OAuth2ErrorCodes.ACCESS_DENIED,
                    "Este acesso não é permitido por esta aplicação", null));
        }

        context.getClaims().claims(claims -> {
            claims.put("tid", tenantId.toString());
            claims.put("tenant_type", tipo.name());
            claims.put("roles", TenantAuthorities.roles(principal.getAuthorities()));
        });
    }
}
