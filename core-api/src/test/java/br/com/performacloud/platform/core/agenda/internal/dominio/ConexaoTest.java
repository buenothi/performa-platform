package br.com.performacloud.platform.core.agenda.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ConexaoTest {

    private static final Instant AGORA = Instant.parse("2026-12-13T12:00:00Z");

    private Conexao conexao() {
        return Conexao.nova(UUID.randomUUID(), "ana", Provedor.MICROSOFT, "ana@outlook.com", "refresh-cifrado",
                "access-cifrado", AGORA.plusSeconds(3600), "Calendars.ReadWrite", AGORA);
    }

    @Test
    void accessTokenPertoDeVencerNaoServe() {
        Conexao c = conexao();
        assertThat(c.accessTokenValido(AGORA)).isTrue();
        assertThat(c.accessTokenValido(AGORA.plusSeconds(3600 - 60))).isFalse();
    }

    @Test
    void renovarTrocaORefreshSoQuandoOProvedorMandaUmNovo() {
        Conexao c = conexao();
        c.renovada("access-2", AGORA.plusSeconds(7200), null, AGORA);
        assertThat(c.refreshTokenCifrado()).isEqualTo("refresh-cifrado");
        c.renovada("access-3", AGORA.plusSeconds(7200), "refresh-2", AGORA);
        assertThat(c.refreshTokenCifrado()).isEqualTo("refresh-2");
        assertThat(c.accessTokenCifrado()).isEqualTo("access-3");
    }

    @Test
    void depoisDeRecusadaPedeReconexaoEDescartaOAccessToken() {
        Conexao c = conexao();
        c.precisaReconectar(AGORA);
        assertThat(c.situacao()).isEqualTo(Conexao.Situacao.RECONECTAR);
        assertThat(c.accessTokenValido(AGORA)).isFalse();
        assertThat(c.accessTokenCifrado()).isNull();
    }

    @Test
    void semRefreshTokenNaoConecta() {
        assertThatThrownBy(() -> Conexao.nova(UUID.randomUUID(), "ana", Provedor.GOOGLE, null, null, "a", AGORA, null, AGORA))
                .isInstanceOf(AgendaException.class).hasMessageContaining("acesso permanente");
    }

    @Test
    void provedorAceitaOCaminhoDaUrl() {
        assertThat(Provedor.de("google")).isEqualTo(Provedor.GOOGLE);
        assertThat(Provedor.de("MICROSOFT").caminho()).isEqualTo("microsoft");
        assertThatThrownBy(() -> Provedor.de("yahoo")).isInstanceOf(ProvedorDesconhecidoException.class);
    }
}
