package br.com.performacloud.platform.bff;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Logout pensado para o SPA: o Angular faz {@code POST /logout} via XHR (com o header CSRF) e recebe
 * {@code 202} com o endereço de saída em {@code Location}. O navegador então navega até o end-session do
 * Auth Server, que encerra a sessão de lá e volta para a raiz desta face.
 *
 * <p>Um 302 não serviria: o XHR seguiria o redirecionamento para outra origem e esbarraria no CORS.
 */
class SpaLogoutSuccessHandler implements LogoutSuccessHandler {

    private final String endSessionUri;

    SpaLogoutSuccessHandler(String endSessionUri) {
        this.endSessionUri = endSessionUri;
    }

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response,
                                Authentication authentication) throws IOException {
        String raiz = ServletUriComponentsBuilder.fromContextPath(request).path("/").build().toUriString();
        String destino = raiz;
        if (authentication != null && authentication.getPrincipal() instanceof OidcUser usuario) {
            destino = UriComponentsBuilder.fromUriString(endSessionUri)
                    .queryParam("id_token_hint", usuario.getIdToken().getTokenValue())
                    .queryParam("post_logout_redirect_uri", raiz)
                    .encode()
                    .build()
                    .toUriString();
        }
        response.setStatus(HttpStatus.ACCEPTED.value());
        response.setHeader(HttpHeaders.LOCATION, destino);
    }
}
