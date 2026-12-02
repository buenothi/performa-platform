package br.com.performacloud.platform.auth.clientes;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.stereotype.Component;

import br.com.performacloud.platform.auth.config.AuthProperties;
import static br.com.performacloud.platform.auth.token.PerformaTokenCustomizer.TENANT_TYPE_SETTING;

/**
 * Registra (ou atualiza) os clientes OAuth declarados em {@code performa.auth.clients} a cada subida.
 * A configuração é a fonte da verdade; o banco guarda o estado exigido pelo Spring Authorization Server.
 */
@Component
@Order(1)
class RegisteredClientsInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RegisteredClientsInitializer.class);

    private final RegisteredClientRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties properties;

    RegisteredClientsInitializer(RegisteredClientRepository repository, PasswordEncoder passwordEncoder,
                                 AuthProperties properties) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        properties.clients().forEach(this::upsert);
    }

    private void upsert(AuthProperties.Client client) {
        if (client.secret() == null || client.secret().isBlank()) {
            throw new IllegalStateException("Cliente OAuth " + client.clientId() + " sem segredo configurado");
        }
        RegisteredClient existente = repository.findByClientId(client.clientId());
        String id = existente != null ? existente.getId() : UUID.randomUUID().toString();

        ClientSettings.Builder clientSettings = ClientSettings.builder()
                .requireProofKey(client.grantTypes().contains("authorization_code"))
                .requireAuthorizationConsent(false);
        if (client.tenantType() != null && !client.tenantType().isBlank()) {
            clientSettings.setting(TENANT_TYPE_SETTING, client.tenantType());
        }

        RegisteredClient.Builder builder = RegisteredClient.withId(id)
                .clientId(client.clientId())
                .clientName(client.name() == null ? client.clientId() : client.name())
                .clientSecret(passwordEncoder.encode(client.secret()))
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .clientSettings(clientSettings.build())
                .tokenSettings(TokenSettings.builder()
                        .accessTokenTimeToLive(client.accessTokenTtl())
                        .refreshTokenTimeToLive(client.refreshTokenTtl())
                        .reuseRefreshTokens(false)
                        .build());
        client.grantTypes().forEach(g -> builder.authorizationGrantType(new AuthorizationGrantType(g)));
        client.scopes().forEach(builder::scope);
        client.redirectUris().forEach(builder::redirectUri);
        client.postLogoutRedirectUris().forEach(builder::postLogoutRedirectUri);

        repository.save(builder.build());
        log.info("Cliente OAuth {} {}", client.clientId(), existente == null ? "registrado" : "atualizado");
    }
}
