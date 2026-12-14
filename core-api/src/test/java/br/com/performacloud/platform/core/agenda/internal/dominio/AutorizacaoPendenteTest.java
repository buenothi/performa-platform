package br.com.performacloud.platform.core.agenda.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;

import org.junit.jupiter.api.Test;

class AutorizacaoPendenteTest {

    private static final Instant AGORA = Instant.parse("2026-12-13T12:00:00Z");

    @Test
    void guardaSoOHashDoStateEODesafioEhOS256DoVerificador() throws Exception {
        AutorizacaoPendente.Nova nova = AutorizacaoPendente.nova("ana", Provedor.GOOGLE, AGORA);

        assertThat(nova.autorizacao().hashDoState()).isNotEqualTo(nova.state()).isEqualTo(AutorizacaoPendente.hash(nova.state()));
        assertThat(nova.autorizacao().verificador()).hasSizeBetween(43, 128); // RFC 7636
        byte[] sha = MessageDigest.getInstance("SHA-256").digest(nova.autorizacao().verificador().getBytes(StandardCharsets.US_ASCII));
        assertThat(nova.desafio()).isEqualTo(Base64.getUrlEncoder().withoutPadding().encodeToString(sha));
        assertThat(nova.autorizacao().expiraEm()).isEqualTo(AGORA.plus(AutorizacaoPendente.VALIDADE));
        assertThat(AutorizacaoPendente.nova("ana", Provedor.GOOGLE, AGORA).state()).isNotEqualTo(nova.state());
    }

    @Test
    void soServeParaAMesmaPessoaEOMesmoProvedorDentroDoPrazo() {
        AutorizacaoPendente a = AutorizacaoPendente.nova("ana", Provedor.GOOGLE, AGORA).autorizacao();

        a.conferir("ana", Provedor.GOOGLE, AGORA.plusSeconds(60));
        assertThatThrownBy(() -> a.conferir("bruno", Provedor.GOOGLE, AGORA))
                .isInstanceOf(AgendaException.class).hasMessageContaining("não é seu");
        assertThatThrownBy(() -> a.conferir("ana", Provedor.MICROSOFT, AGORA))
                .isInstanceOf(AgendaException.class);
        assertThatThrownBy(() -> a.conferir("ana", Provedor.GOOGLE, AGORA.plus(AutorizacaoPendente.VALIDADE)))
                .isInstanceOf(AgendaException.class).hasMessageContaining("10 minutos");
    }
}
