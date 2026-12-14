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

/** Outlook pela Microsoft Graph contra um servidor falso com as respostas documentadas. */
class MicrosoftGraphAgendaHttpTest {

    private static final Instant AGORA = Instant.parse("2026-12-13T12:00:00Z");
    private static final ZoneId SP = ZoneId.of("America/Sao_Paulo");
    private static final AppOAuth APP = new AppOAuth("app-id", "segredo", Map.of());

    private final ServidorFalso ms = new ServidorFalso();
    private final MicrosoftGraphAgendaHttp cliente = new MicrosoftGraphAgendaHttp(Clock.fixed(AGORA, ZoneOffset.UTC),
            ms.base() + "/login", ms.base() + "/graph");

    @AfterEach
    void parar() {
        ms.close();
    }

    @Test
    void semLocatarioUsaCommonParaAceitarContaPessoal() {
        String url = cliente.urlDeAutorizacao(APP, "http://volta", "st", "desafio");
        assertThat(url).startsWith(ms.base() + "/login/common/oauth2/v2.0/authorize?");
        var q = UriComponentsBuilder.fromUriString(url).build().getQueryParams();
        assertThat(q.getFirst("scope")).isEqualTo("openid%20email%20offline_access%20User.Read%20Calendars.ReadWrite");
        assertThat(q.getFirst("code_challenge")).isEqualTo("desafio");

        String doM365 = cliente.urlDeAutorizacao(new AppOAuth("app-id", "s", Map.of("tenant", "abc-123")), "http://volta", "st", "d");
        assertThat(doM365).startsWith(ms.base() + "/login/abc-123/oauth2/v2.0/authorize?");
    }

    @Test
    void renovarGuardaORefreshTokenNovoQueAMicrosoftDevolve() {
        ms.rota("/login/common/oauth2/v2.0/token", p -> new Resposta(200, """
                {"token_type":"Bearer","scope":"Calendars.ReadWrite User.Read","expires_in":4200,"ext_expires_in":4200,
                 "access_token":"eyJ0","refresh_token":"M.R3_novo"}"""));

        Tokens t = cliente.renovar(APP, "M.R3_velho");

        assertThat(t.refreshToken()).isEqualTo("M.R3_novo");
        assertThat(t.expiraEm()).isEqualTo(AGORA.plusSeconds(4200));
        assertThat(ms.pedidosEm("/login/common/oauth2/v2.0/token").get(0).formulario())
                .containsEntry("grant_type", "refresh_token").containsEntry("refresh_token", "M.R3_velho")
                .containsKey("scope");
    }

    @Test
    void contaPessoalSemMailUsaOUserPrincipalName() {
        ms.rota("/graph/me", p -> new Resposta(200, "{\"mail\":null,\"userPrincipalName\":\"thiago@outlook.com\"}"));
        assertThat(cliente.conta("eyJ0")).isEqualTo("thiago@outlook.com");
    }

    @Test
    void leACalendarViewEmUtcComDiaInteiroTeamsEPaginas() {
        ms.rota("/graph/me/calendarView", p -> p.query().contains("skip=2")
                ? new Resposta(200, """
                    {"value":[{"id":"c","subject":"Feriado","isAllDay":true,"isCancelled":false,
                      "start":{"dateTime":"2026-12-25T00:00:00.0000000","timeZone":"UTC"},
                      "end":{"dateTime":"2026-12-26T00:00:00.0000000","timeZone":"UTC"},"webLink":"https://outlook.live.com/c"}]}""")
                : new Resposta(200, """
                    {"@odata.nextLink":"%s/graph/me/calendarView?skip=2","value":[
                      {"id":"a","subject":"Proposta Alfa Corretora","isAllDay":false,"isCancelled":false,
                       "start":{"dateTime":"2026-12-14T13:00:00.0000000","timeZone":"UTC"},
                       "end":{"dateTime":"2026-12-14T14:00:00.0000000","timeZone":"UTC"},
                       "location":{"displayName":"Microsoft Teams Meeting"},
                       "onlineMeeting":{"joinUrl":"https://teams.microsoft.com/l/meetup-join/x"},"webLink":"https://outlook.live.com/a"},
                      {"id":"b","subject":"Cancelada","isAllDay":false,"isCancelled":true,
                       "start":{"dateTime":"2026-12-14T15:00:00.0000000"},"end":{"dateTime":"2026-12-14T16:00:00.0000000"}}
                    ]}""".formatted(ms.base())));

        List<EventoDeAgenda> eventos = cliente.eventos("eyJ0", Instant.parse("2026-12-14T03:00:00Z"),
                Instant.parse("2026-12-28T03:00:00Z"), SP);

        assertThat(eventos).extracting(EventoDeAgenda::id).containsExactly("a", "c");
        assertThat(eventos.get(0).inicio()).isEqualTo(Instant.parse("2026-12-14T13:00:00Z"));
        assertThat(eventos.get(0).linkDaReuniao()).startsWith("https://teams.microsoft.com/");
        assertThat(eventos.get(0).provedor()).isEqualTo("MICROSOFT");
        assertThat(eventos.get(1).diaInteiro()).isTrue();
        assertThat(eventos.get(1).inicio()).isEqualTo(Instant.parse("2026-12-25T03:00:00Z"));
        var primeiro = ms.pedidosEm("/graph/me/calendarView").get(0);
        assertThat(primeiro.cabecalhos()).containsEntry("prefer", "outlook.timezone=\"UTC\"");
        assertThat(primeiro.query()).contains("startDateTime=2026-12-14T03:00:00Z").contains("$select=");
    }

    @Test
    void consentimentoRevogadoPedeReconexao() {
        ms.rota("/login/common/oauth2/v2.0/token", p -> new Resposta(400,
                "{\"error\":\"invalid_grant\",\"error_description\":\"AADSTS70000: The user or administrator has not consented\"}"));
        assertThatThrownBy(() -> cliente.renovar(APP, "M.R3"))
                .isInstanceOfSatisfying(AgendaException.class, e -> assertThat(e.motivo()).isEqualTo(AgendaException.Motivo.RECONECTAR));
    }
}
