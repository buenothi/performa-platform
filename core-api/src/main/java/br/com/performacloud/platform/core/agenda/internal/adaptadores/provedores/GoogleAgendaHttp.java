package br.com.performacloud.platform.core.agenda.internal.adaptadores.provedores;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.performacloud.platform.core.agenda.EventoDeAgenda;
import br.com.performacloud.platform.core.agenda.internal.aplicacao.ClienteDeAgenda;
import br.com.performacloud.platform.core.agenda.internal.dominio.Provedor;

/**
 * Google Calendar API v3 com OAuth 2.0 do Google. Pede {@code calendar.events} (ler e criar eventos) para que os
 * follow-ups do funil possam entrar na agenda sem pedir a conexão de novo. Lê a agenda principal ({@code primary}).
 */
@Component
class GoogleAgendaHttp extends ClienteOAuthHttp implements ClienteDeAgenda {

    static final String ESCOPOS = "openid email https://www.googleapis.com/auth/calendar.events";

    private final String autorizacaoUrl;
    private final String tokenUrl;
    private final String revogacaoUrl;
    private final String usuarioUrl;
    private final String apiUrl;

    GoogleAgendaHttp(Clock clock,
                     @Value("${performa.agenda.google.autorizacao-url:https://accounts.google.com/o/oauth2/v2/auth}") String autorizacaoUrl,
                     @Value("${performa.agenda.google.token-url:https://oauth2.googleapis.com/token}") String tokenUrl,
                     @Value("${performa.agenda.google.revogacao-url:https://oauth2.googleapis.com/revoke}") String revogacaoUrl,
                     @Value("${performa.agenda.google.usuario-url:https://openidconnect.googleapis.com/v1/userinfo}") String usuarioUrl,
                     @Value("${performa.agenda.google.api-url:https://www.googleapis.com/calendar/v3}") String apiUrl) {
        super(Provedor.GOOGLE.nome(), clock);
        this.autorizacaoUrl = autorizacaoUrl;
        this.tokenUrl = tokenUrl;
        this.revogacaoUrl = revogacaoUrl;
        this.usuarioUrl = usuarioUrl;
        this.apiUrl = apiUrl;
    }

    @Override
    public Provedor provedor() {
        return Provedor.GOOGLE;
    }

    @Override
    public String urlDeAutorizacao(AppOAuth app, String enderecoDeRetorno, String state, String desafioPkce) {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("client_id", app.clientId());
        p.put("redirect_uri", enderecoDeRetorno);
        p.put("response_type", "code");
        p.put("scope", ESCOPOS);
        // offline + consent: o Google só devolve refresh token assim, e sem ele a conexão cai em 1 hora.
        p.put("access_type", "offline");
        p.put("prompt", "consent");
        p.put("include_granted_scopes", "true");
        p.put("state", state);
        p.put("code_challenge", desafioPkce);
        p.put("code_challenge_method", "S256");
        return comParametros(UriComponentsBuilder.fromUriString(autorizacaoUrl), p);
    }

    @Override
    public Tokens trocarCodigo(AppOAuth app, String enderecoDeRetorno, String codigo, String verificadorPkce) {
        MultiValueMap<String, String> f = credenciais(app);
        f.add("grant_type", "authorization_code");
        f.add("code", codigo);
        f.add("redirect_uri", enderecoDeRetorno);
        f.add("code_verifier", verificadorPkce);
        return pedirToken(tokenUrl, f);
    }

    @Override
    public Tokens renovar(AppOAuth app, String refreshToken) {
        MultiValueMap<String, String> f = credenciais(app);
        f.add("grant_type", "refresh_token");
        f.add("refresh_token", refreshToken);
        return pedirToken(tokenUrl, f);
    }

    @Override
    public String conta(String accessToken) {
        return texto(ler(URI.create(usuarioUrl), accessToken, h -> { }), "email");
    }

    @Override
    public List<EventoDeAgenda> eventos(String accessToken, Instant de, Instant ate, ZoneId fuso) {
        List<EventoDeAgenda> eventos = new ArrayList<>();
        String pagina = null;
        for (int i = 0; i < PAGINAS; i++) {
            UriComponentsBuilder b = UriComponentsBuilder.fromUriString(apiUrl).path("/calendars/primary/events")
                    .queryParam("timeMin", de.toString())
                    .queryParam("timeMax", ate.toString())
                    .queryParam("singleEvents", "true")
                    .queryParam("orderBy", "startTime")
                    .queryParam("maxResults", "250");
            if (pagina != null) {
                b.queryParam("pageToken", pagina);
            }
            Map<String, Object> r = ler(b.encode().build().toUri(), accessToken, h -> { });
            for (Map<String, Object> item : lista(r, "items")) {
                if (!"cancelled".equals(texto(item, "status"))) {
                    eventos.add(evento(item, fuso));
                }
            }
            pagina = texto(r, "nextPageToken");
            if (pagina == null) {
                break;
            }
        }
        return eventos;
    }

    @Override
    public void revogar(AppOAuth app, String refreshToken) {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("token", refreshToken);
        http.post().uri(URI.create(revogacaoUrl))
                .contentType(org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED)
                .body(f).retrieve().toBodilessEntity();
    }

    static EventoDeAgenda evento(Map<String, Object> item, ZoneId fuso) {
        Map<String, Object> inicio = mapa(item, "start");
        Map<String, Object> fim = mapa(item, "end");
        boolean diaInteiro = texto(inicio, "dateTime") == null;
        String linkDaReuniao = texto(item, "hangoutLink");
        if (linkDaReuniao == null) {
            linkDaReuniao = lista(mapa(item, "conferenceData"), "entryPoints").stream()
                    .filter(p -> "video".equals(texto(p, "entryPointType")))
                    .map(p -> texto(p, "uri")).findFirst().orElse(null);
        }
        return new EventoDeAgenda(Provedor.GOOGLE.name(), texto(item, "id"),
                texto(item, "summary") == null ? "(sem título)" : texto(item, "summary"),
                instante(inicio, fuso), instante(fim, fuso), diaInteiro, texto(item, "location"), linkDaReuniao,
                texto(item, "htmlLink"));
    }

    /** {@code dateTime} vem com o deslocamento ({@code 2026-12-14T10:00:00-03:00}); dia inteiro vem só com {@code date}. */
    private static Instant instante(Map<String, Object> quando, ZoneId fuso) {
        String dataHora = texto(quando, "dateTime");
        if (dataHora != null) {
            return OffsetDateTime.parse(dataHora).toInstant();
        }
        return LocalDate.parse(texto(quando, "date")).atStartOfDay(fuso).toInstant();
    }

    private static MultiValueMap<String, String> credenciais(AppOAuth app) {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("client_id", app.clientId());
        f.add("client_secret", app.clientSecret());
        return f;
    }
}
