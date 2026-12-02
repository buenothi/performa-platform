package br.com.performacloud.platform.core.shared;

import java.io.IOException;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Popula o {@link TenantContext} a partir do JWT já validado e o limpa ao fim da requisição. */
class TenantContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token) {
            Jwt jwt = token.getToken();
            String tid = jwt.getClaimAsString("tid");
            String tipo = jwt.getClaimAsString("tenant_type");
            if (tid != null && tipo != null) {
                TenantContext.definir(new TenantContext(UUID.fromString(tid), TipoTenant.valueOf(tipo), jwt.getSubject()));
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.limpar();
        }
    }
}
