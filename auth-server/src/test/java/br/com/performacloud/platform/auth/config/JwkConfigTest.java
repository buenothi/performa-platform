package br.com.performacloud.platform.auth.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JwkConfigTest {

    @TempDir
    Path pasta;

    @Test
    void criaAChaveNoPrimeiroStartEReaproveitaNosSeguintes() throws Exception {
        Path arquivo = pasta.resolve("chaves/jwk.pem");

        KeyPair primeira = JwkConfig.carregarOuCriar(arquivo);
        KeyPair depoisDoRestart = JwkConfig.carregarOuCriar(arquivo);

        assertThat(Files.readString(arquivo)).startsWith("-----BEGIN PRIVATE KEY-----");
        assertThat(depoisDoRestart.getPublic().getEncoded()).isEqualTo(primeira.getPublic().getEncoded());
    }
}
