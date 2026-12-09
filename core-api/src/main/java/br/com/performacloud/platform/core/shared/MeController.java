package br.com.performacloud.platform.core.shared;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/v1/me}: quem está logado (id, nome e e-mail), em qual tenant e com quais permissões. */
@RestController
@RequestMapping("/api/v1/me")
class MeController {

    @GetMapping
    MeResponse me(@AuthenticationPrincipal Jwt jwt, JwtAuthenticationToken authentication) {
        TenantContext tenant = TenantContext.exigir();
        List<String> authorities = authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        return new MeResponse(
                jwt.getSubject(),
                jwt.getClaimAsString("name"),
                jwt.getClaimAsString("email"),
                tenant.tenantId(),
                tenant.tipo(),
                authorities.stream().filter(a -> a.startsWith("ROLE_")).map(a -> a.substring(5)).sorted().toList(),
                authorities.stream().filter(a -> a.contains(":")).sorted().toList());
    }

    record MeResponse(String usuarioId, String nome, String email, UUID tenantId, TipoTenant tenantType, List<String> papeis, List<String> permissoes) {
    }
}
