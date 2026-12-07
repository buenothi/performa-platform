package br.com.performacloud.platform.auth.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

/**
 * Chave de assinatura dos tokens, nesta ordem de preferência:
 * <ol>
 *   <li>{@code AUTH_JWK_PRIVATE_KEY_PEM}: a chave vem do cofre (produção);</li>
 *   <li>{@code AUTH_JWK_KEY_FILE}: a chave fica num arquivo (volume no Compose); no primeiro start o arquivo
 *       é criado com uma chave nova e, dali em diante, reaproveitado;</li>
 *   <li>nenhum dos dois: chave efêmera, e todo token emitido morre no restart (só testes).</li>
 * </ol>
 * Sem chave estável, os BFFs ficam com tokens que a Core API não aceita mais depois de um restart.
 */
@Configuration(proxyBeanMethods = false)
public class JwkConfig {

    private static final Logger log = LoggerFactory.getLogger(JwkConfig.class);

    @Bean
    JWKSource<SecurityContext> jwkSource(AuthProperties properties) {
        AuthProperties.Jwk jwk = properties.jwk();
        KeyPair keyPair;
        if (temTexto(jwk.privateKeyPem())) {
            keyPair = fromPem(jwk.privateKeyPem());
        } else if (temTexto(jwk.keyFile())) {
            keyPair = carregarOuCriar(Path.of(jwk.keyFile()));
        } else {
            log.warn("Nenhuma chave configurada (AUTH_JWK_PRIVATE_KEY_PEM ou AUTH_JWK_KEY_FILE): "
                    + "usando chave RSA efêmera, que muda a cada restart (apenas testes)");
            keyPair = generate();
        }
        RSAKey.Builder builder = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic()).privateKey(keyPair.getPrivate());
        if (temTexto(jwk.keyId())) {
            builder.keyID(jwk.keyId());
        } else {
            // kid derivado da própria chave: estável entre restarts quando a chave é a mesma.
            try {
                builder.keyIDFromThumbprint();
            } catch (JOSEException e) {
                throw new IllegalStateException(e);
            }
        }
        RSAKey rsaKey = builder.build();
        return new ImmutableJWKSet<>(new JWKSet(rsaKey));
    }

    @Bean
    JwtDecoder jwtDecoder(JWKSource<SecurityContext> jwkSource) {
        return NimbusJwtDecoder.withJwkSource(jwkSource).build();
    }

    static KeyPair carregarOuCriar(Path arquivo) {
        try {
            if (Files.exists(arquivo)) {
                return fromPem(Files.readString(arquivo, StandardCharsets.US_ASCII));
            }
            KeyPair novo = generate();
            Path pasta = arquivo.toAbsolutePath().getParent();
            if (pasta != null) {
                Files.createDirectories(pasta);
            }
            String pem = "-----BEGIN PRIVATE KEY-----\n"
                    + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                            .encodeToString(novo.getPrivate().getEncoded())
                    + "\n-----END PRIVATE KEY-----\n";
            Files.writeString(arquivo, pem, StandardCharsets.US_ASCII);
            try {
                Files.setPosixFilePermissions(arquivo, PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException e) {
                // sistema de arquivos sem POSIX (Windows): segue sem restringir
            }
            log.info("Chave de assinatura criada em {}", arquivo);
            return novo;
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível ler ou criar a chave em " + arquivo, e);
        }
    }

    private static boolean temTexto(String valor) {
        return valor != null && !valor.isBlank();
    }

    private static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static KeyPair fromPem(String pem) {
        String base64 = pem.replaceAll("-----(BEGIN|END) PRIVATE KEY-----", "").replaceAll("\\s", "");
        try {
            KeyFactory factory = KeyFactory.getInstance("RSA");
            RSAPrivateCrtKey privateKey = (RSAPrivateCrtKey) factory.generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
            RSAPublicKey publicKey = (RSAPublicKey) factory.generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
            return new KeyPair(publicKey, privateKey);
        } catch (NoSuchAlgorithmException | InvalidKeySpecException | ClassCastException e) {
            throw new IllegalStateException("Chave privada inválida: esperado RSA em PEM PKCS#8", e);
        }
    }
}
