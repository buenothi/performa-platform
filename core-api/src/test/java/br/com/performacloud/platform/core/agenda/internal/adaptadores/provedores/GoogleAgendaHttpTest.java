package br.com.performacloud.platform.core.agenda.internal.adaptadores.provedores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.performacloud.platform.core.agenda.EventoDeAgenda;
import br.com.performacloud.platform.core.agenda.internal.adaptadores.provedores.ServidorFalso.Resposta;
import br.com.performacloud.platform.core.agenda.internal.aplicacao.ClienteDeAgenda.AppOAuth;
import br.com.performacloud.platform.core.agenda.internal.aplicacao.ClienteDeAgenda.Tokens;
import br.com.performacloud.platform.core.agenda.internal.dominio.AgendaException;

/** Google Calendar contra um servidor falso com as respostas documentadas da API v3 e do OAuth do Google. */
class GoogleAgendaHttpTest {

    private static final Instant AGORA = Instant.parse("2026-12-13T12:00:00Z");
    private static final ZoneId SP = ZoneId.of("America/Sao_Paulo");
    private static final AppOAuth APP = new AppOAuth("cliente-123", "segredo-456", Map.of());

    private final ServidorFalso google = new ServidorFalso();
    private final GoogleAgendaHttp cliente = new GoogleAgendaHttp(Clock.fixed(AGORA, ZoneOffset.UTC),
            google.base() + "/auth", google.base() + "/token", google.base() + "/revoke", google.base() + "/userinfo",
            google.base() + "/calendar/v3");

    @AfterEach
    void parar() {
        google.close();
    }

    @Test
    void urlDeAutorizacaoPedeAcessoOfflineComPkce() {
        String url = cliente.urlDeAutorizacao(APP, "https://manager.performacloud.com.br/api/v1/agenda/retorno/google", "st", "desafio");
        var q = UriComponentsBuilder.fromUriString(url).build().getQueryParams();
        assertThat(url).startsWith(google.base() + "/auth?");
        assertThat(q.getFirst("client_id")).isEqualTo("cliente-123");
        assertThat(q.getFirst("access_type")).isEqualTo("offline");
        assertThat(q.getFirst("prompt")).isEqualTo("consent");
        assertThat(q.getFirst("code_challenge_method")).isEqualTo("S256");
        assertThat(q.getFirst("scope")).isEqualTo("openid%20email%20https%3A%2F%2Fwww.googleapis.com%2Fauth%2Fcalendar.events");
        assertThat(q.getFirst("redirect_uri")).isEqualTo("https%3A%2F%2Fmanager.performacloud.com.br%2Fapi%2Fv1%2Fagenda%2Fretorno%2Fgoogle");
    }

    @Test
    void trocaOCodigoComOVerificadorELeAConta() {
        google.rota("/token", p -> new Resposta(200, """
                {"access_token":"ya29.abc","expires_in":3599,"refresh_token":"1//rt","scope":"openid email","token_type":"Bearer"}"""));
        google.rota("/userinfo", p -> new Resposta(200, "{\"sub\":\"1\",\"email\":\"thiago@gmail.com\"}"));

        Tokens t = cliente.trocarCodigo(APP, "http://volta", "codigo", "verificador");

        assertThat(t.accessToken()).isEqualTo("ya29.abc");
        assertThat(t.refreshToken()).isEqualTo("1//rt");
        assertThat(t.expiraEm()).isEqualTo(AGORA.plusSeconds(3599));
        var form = google.pedidosEm("/token").get(0).formulario();
        assertThat(form).containsEntry("grant_type", "authorization_code").containsEntry("code_verifier", "verificador")
                .containsEntry("client_secret", "segredo-456").containsEntry("redirect_uri", "http://volta");
        assertThat(cliente.conta("ya29.abc")).isEqualTo("thiago@gmail.com");
        assertThat(google.pedidosEm("/userinfo").get(0).cabecalhos()).containsEntry("authorization", "Bearer ya29.abc");
    }

    @Test
    void refreshTokenRevogadoPedeReconexao() {
        google.rota("/token", p -> new Resposta(400, "{\"error\":\"invalid_grant\",\"error_description\":\"Token has been expired or revoked.\"}"));
        assertThatThrownBy(() -> cliente.renovar(APP, "1//rt"))
                .isInstanceOfSatisfying(AgendaException.class, e -> assertThat(e.motivo()).isEqualTo(AgendaException.Motivo.RECONECTAR));
    }

    @Test
    void appErradoAvisaOAdministrador() {
        google.rota("/token", p -> new Resposta(401, "{\"error\":\"invalid_client\"}"));
        assertThatThrownBy(() -> cliente.renovar(APP, "1//rt"))
                .isInstanceOfSatisfying(AgendaException.class, e -> assertThat(e.motivo()).isEqualTo(AgendaException.Motivo.NAO_CONFIGURADA));
    }

    @Test
    void leEventosComHorarioDiaInteiroMeetEPaginas() {
        google.rota("/calendar/v3/calendars/primary/events", p -> p.query().contains("pageToken=pg2")
                ? new Resposta(200, """
                    {"items":[{"id":"c","status":"confirmed","summary":"Dia do cliente","start":{"date":"2026-12-16"},
                      "end":{"date":"2026-12-17"},"htmlLink":"https://calendar.google.com/c"}]}""")
                : new Resposta(200, """
                    {"nextPageToken":"pg2","items":[
                      {"id":"a","status":"confirmed","summary":"Diagnóstico Silva & Moraes","location":"Av. Paulista, 1000",
                       "start":{"dateTime":"2026-12-14T10:00:00-03:00","timeZone":"America/Sao_Paulo"},
                       "end":{"dateTime":"2026-12-14T11:00:00-03:00"},"hangoutLink":"https://meet.google.com/abc-defg-hij",
                       "htmlLink":"https://calendar.google.com/a"},
                      {"id":"b","status":"cancelled","summary":"Cancelado","start":{"dateTime":"2026-12-14T15:00:00Z"},"end":{"dateTime":"2026-12-14T16:00:00Z"}},
                      {"id":"d","status":"confirmed","start":{"dateTime":"2026-12-15T09:00:00Z"},"end":{"dateTime":"2026-12-15T09:30:00Z"},
                       "conferenceData":{"entryPoints":[{"entryPointType":"phone","uri":"tel:+55"},{"entryPointType":"video","uri":"https://zoom.us/j/1"}]}}
                    ]}"""));

        List<EventoDeAgenda> eventos = cliente.eventos("ya29", Instant.parse("2026-12-14T03:00:00Z"),
                Instant.parse("2026-12-21T03:00:00Z"), SP);

        assertThat(eventos).extracting(EventoDeAgenda::id).containsExactly("a", "d", "c");
        EventoDeAgenda a = eventos.get(0);
        assertThat(a.inicio()).isEqualTo(Instant.parse("2026-12-14T13:00:00Z"));
        assertThat(a.linkDaReuniao()).isEqualTo("https://meet.google.com/abc-defg-hij");
        assertThat(a.local()).isEqualTo("Av. Paulista, 1000");
        assertThat(a.provedor()).isEqualTo("GOOGLE");
        assertThat(eventos.get(1).titulo()).isEqualTo("(sem título)");
        assertThat(eventos.get(1).linkDaReuniao()).isEqualTo("https://zoom.us/j/1");
        EventoDeAgenda c = eventos.get(2);
        assertThat(c.diaInteiro()).isTrue();
        assertThat(c.inicio()).isEqualTo(Instant.parse("2026-12-16T03:00:00Z"));
        assertThat(c.fim()).isEqualTo(Instant.parse("2026-12-17T03:00:00Z"));
        String query = google.pedidosEm("/calendar/v3/calendars/primary/events").get(0).query();
        assertThat(query).contains("singleEvents=true").contains("timeMin=2026-12-14T03:00:00Z");
    }

    @Test
    void tokenRecusadoNaLeituraPedeReconexao() {
        google.rota("/calendar/v3/calendars/primary/events", p -> new Resposta(401, "{\"error\":{\"code\":401}}"));
        assertThatThrownBy(() -> cliente.eventos("velho", AGORA, AGORA.plusSeconds(3600), SP))
                .isInstanceOfSatisfying(AgendaException.class, e -> assertThat(e.motivo()).isEqualTo(AgendaException.Motivo.RECONECTAR));
    }
}
