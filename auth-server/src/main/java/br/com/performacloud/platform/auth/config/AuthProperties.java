package br.com.performacloud.platform.auth.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuração do Authorization Server da Performa.
 *
 * @param issuer URL pública do Auth Server (ex.: https://auth.performacloud.com.br)
 * @param jwk chave de assinatura dos tokens
 * @param clients clientes OAuth registrados na subida (Service Manager, Smart Cloud, integrações)
 * @param bootstrap primeiro administrador do time Performa, criado só se ainda não houver nenhum
 */
@ConfigurationProperties("performa.auth")
public record AuthProperties(
        String issuer,
        Jwk jwk,
        List<Client> clients,
        Bootstrap bootstrap) {

    public AuthProperties {
        clients = clients == null ? List.of() : List.copyOf(clients);
        jwk = jwk == null ? new Jwk(null, null, null) : jwk;
        bootstrap = bootstrap == null ? new Bootstrap(null, null, null) : bootstrap;
    }

    /**
     * @param keyId identificador da chave publicado no JWKS
     * @param privateKeyPem chave RSA privada em PEM PKCS#8; vazia gera uma chave efêmera (só desenvolvimento)
     */
    /**
     * @param privateKeyPem chave em PEM PKCS#8 (produção, vinda do cofre)
     * @param keyFile arquivo onde a chave é guardada; criado com uma chave nova se não existir (Compose/VPS)
     */
    public record Jwk(String keyId, String privateKeyPem, String keyFile) {
    }

    /**
     * @param clientId identificador do cliente OAuth
     * @param secret segredo em texto (vem de variável de ambiente); é gravado com hash
     * @param name nome exibido
     * @param tenantType tipo de tenant aceito por este cliente (OPERADOR ou CLIENTE); vazio aceita qualquer um
     * @param redirectUris URIs de retorno do authorization code
     * @param postLogoutRedirectUris URIs de retorno após logout
     * @param grantTypes grants permitidos
     * @param scopes escopos permitidos
     * @param accessTokenTtl validade do access token
     * @param refreshTokenTtl validade do refresh token
     */
    public record Client(
            String clientId,
            String secret,
            String name,
            String tenantType,
            List<String> redirectUris,
            List<String> postLogoutRedirectUris,
            @DefaultValue({"authorization_code", "refresh_token"}) List<String> grantTypes,
            @DefaultValue({"openid", "profile", "email"}) List<String> scopes,
            @DefaultValue("10m") Duration accessTokenTtl,
            @DefaultValue("12h") Duration refreshTokenTtl) {

        public Client {
            redirectUris = redirectUris == null ? List.of() : List.copyOf(redirectUris);
            postLogoutRedirectUris = postLogoutRedirectUris == null ? List.of() : List.copyOf(postLogoutRedirectUris);
        }
    }

    /**
     * @param adminEmail e-mail do primeiro administrador
     * @param adminPassword senha inicial (trocar no primeiro acesso)
     * @param adminName nome exibido
     */
    public record Bootstrap(String adminEmail, String adminPassword, String adminName) {

        public boolean configured() {
            return adminEmail != null && !adminEmail.isBlank() && adminPassword != null && !adminPassword.isBlank();
        }
    }
}
