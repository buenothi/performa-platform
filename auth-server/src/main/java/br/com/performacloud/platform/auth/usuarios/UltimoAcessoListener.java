package br.com.performacloud.platform.auth.usuarios;

import java.util.UUID;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Component;

/** Anota o último login por senha; aparece na lista de usuários do Service Manager. */
@Component
class UltimoAcessoListener {

    private final JdbcClient jdbc;

    UltimoAcessoListener(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @EventListener
    void aoEntrar(AuthenticationSuccessEvent evento) {
        if (!(evento.getAuthentication() instanceof UsernamePasswordAuthenticationToken token)) {
            return;
        }
        try {
            UUID id = UUID.fromString(token.getName());
            jdbc.sql("update identidade.usuario set ultimo_acesso_em = now() where id = :id").param("id", id).update();
        } catch (IllegalArgumentException e) {
            // Cliente OAuth autenticando com client_secret_basic: não é usuário.
        }
    }
}
