package br.com.performacloud.platform.core.telefonia.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;

class RamalTest {

    private static final Instant AGORA = Instant.parse("2026-12-13T12:00:00Z");

    @Test
    void usuarioSipVazioUsaONumero() {
        Ramal r = new Ramal("u1", new Ramal.Dados(" 2001 ", "", "  ", false), null, AGORA, "adm", 0);
        assertThat(r.numero()).isEqualTo("2001");
        assertThat(r.usuarioSip()).isEqualTo("2001");
        assertThat(r.nomeExibicao()).isNull();
        assertThat(r.contextoDaSenha()).isEqualTo("TELEFONIA.ramal.u1");
    }

    @Test
    void ativarExigeSenha() {
        assertThatThrownBy(() -> new Ramal("u1", new Ramal.Dados("2001", null, null, true), null, AGORA, "adm", 0))
                .hasMessageContaining("senha");
        Ramal r = new Ramal("u1", new Ramal.Dados("2001", null, null, true), "v1:xx", AGORA, "adm", 0);
        assertThat(r.ativo()).isTrue();
    }

    @Test
    void validaCampos() {
        assertThatThrownBy(() -> new Ramal("u1", new Ramal.Dados("20a1", null, null, false), null, AGORA, "adm", 0))
                .hasMessageContaining("Ramal inválido");
        assertThatThrownBy(() -> new Ramal("u1", new Ramal.Dados("2001", "user sip", null, false), null, AGORA, "adm", 0))
                .hasMessageContaining("Usuário SIP");
        assertThatThrownBy(() -> new Ramal("u1", new Ramal.Dados("2001", null, "Ana <x>", false), null, AGORA, "adm", 0))
                .hasMessageContaining("Nome de exibição");
    }

    @Test
    void centralSeparaStunDeTurn() {
        Central c = Central.de(Map.of("servidor_wss", "wss://pabx.exemplo.com.br:8089/ws", "dominio_sip", "pabx.exemplo.com.br",
                "servidores_ice", "stun:stun.l.google.com:19302, turn:turn.exemplo.com.br:3478",
                "turn_usuario", "performa", "turn_senha", "segredo"));
        assertThat(c.servidoresIce()).containsExactly(
                new Central.ServidorIce("stun:stun.l.google.com:19302", null, null),
                new Central.ServidorIce("turn:turn.exemplo.com.br:3478", "performa", "segredo"));
        assertThatThrownBy(() -> Central.de(Map.of("dominio_sip", "x"))).isInstanceOf(TelefoniaIndisponivelException.class);
    }
}
