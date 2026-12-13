package br.com.performacloud.platform.core.agenda.internal.adaptadores.provedores;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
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
 * Outlook pela Microsoft Graph, com a plataforma de identidade da Microsoft (v2.0). O locatário padrão é
 * {@code common}: aceita conta pessoal (Outlook.com, Hotmail) e conta de qualquer Microsoft 365, o que a Performa
 * precisa enquanto não tem M365. Quando tiver, basta pôr o ID do locatário na integração. Pede
 * {@code Calendars.ReadWrite} para os follow-ups do funil poderem entrar na agenda depois.
 */
@Component
class MicrosoftGraphAgendaHttp extends ClienteOAuthHttp implements ClienteDeAgenda {

    static final String ESCOPOS = "openid email offline_access User.Read Calendars.ReadWrite";

    private final String loginUrl;
    private final String graphUrl;

    MicrosoftGraphAgendaHttp(Clock clock,
                             @Value("${performa.agenda.microsoft.login-url:https://login.microsoftonline.com}") String loginUrl,
                             @Value("${performa.agenda.microsoft.graph-url:https://graph.microsoft.com/v1.0}") String graphUrl) {
        super(Provedor.MICROSOFT.nome(), clock);
        this.loginUrl = loginUrl;
        this.graphUrl = graphUrl;
    }

    @Override
    public Provedor provedor() {
        return Provedor.MICROSOFT;
    }

    @Override
    public String urlDeAutorizacao(AppOAuth app, String enderecoDeRetorno, String state, String desafioPkce) {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("client_id", app.clientId());
        p.put("redirect_uri", enderecoDeRetorno);
        p.put("response_type", "code");
        p.put("response_mode", "query");
        p.put("scope", ESCOPOS);
        p.put("prompt", "select_account");
        p.put("state", state);
        p.put("code_challenge", desafioPkce);
        p.put("code_challenge_method", "S256");
        return comParametros(UriComponentsBuilder.fromUriString(loginUrl).pathSegment(locatario(app), "oauth2", "v2.0", "authorize"), p);
    }

    @Override
    public Tokens trocarCodigo(AppOAuth app, String enderecoDeRetorno, String codigo, String verificadorPkce) {
        MultiValueMap<String, String> f = credenciais(app);
        f.add("grant_type", "authorization_code");
        f.add("code", codigo);
        f.add("redirect_uri", enderecoDeRetorno);
        f.add("code_verifier", verificadorPkce);
        return pedirToken(tokenUrl(app), f);
    }

    /** A Microsoft devolve um refresh token novo a cada renovação; o serviço guarda o novo. */
    @Override
    public Tokens renovar(AppOAuth app, String refreshToken) {
        MultiValueMap<String, String> f = credenciais(app);
        f.add("grant_type", "refresh_token");
        f.add("refresh_token", refreshToken);
        return pedirToken(tokenUrl(app), f);
    }

    /** Conta pessoal às vezes vem sem {@code mail}; aí o {@code userPrincipalName} é o e-mail. */
    @Override
    public String conta(String accessToken) {
        Map<String, Object> eu = ler(URI.create(graphUrl + "/me?$select=mail,userPrincipalName"), accessToken, h -> { });
        return texto(eu, "mail") != null ? texto(eu, "mail") : texto(eu, "userPrincipalName");
    }

    @Override
    public List<EventoDeAgenda> eventos(String accessToken, Instant de, Instant ate, ZoneId fuso) {
        List<EventoDeAgenda> eventos = new ArrayList<>();
        URI pagina = UriComponentsBuilder.fromUriString(graphUrl).path("/me/calendarView")
                .queryParam("startDateTime", de.toString())
                .queryParam("endDateTime", ate.toString())
                .queryParam("$top", "250")
                .queryParam("$orderby", "start/dateTime")
                .queryParam("$select", "id,subject,start,end,isAllDay,isCancelled,location,webLink,onlineMeeting")
                .encode().build().toUri();
        for (int i = 0; i < PAGINAS && pagina != null; i++) {
            // Horários em UTC: o fuso de cada pessoa no Outlook não importa para a conversão.
            Map<String, Object> r = ler(pagina, accessToken, h -> h.add("Prefer", "outlook.timezone=\"UTC\""));
            for (Map<String, Object> item : lista(r, "value")) {
                if (!Boolean.TRUE.equals(item.get("isCancelled"))) {
                    eventos.add(evento(item, fuso));
                }
            }
            String proxima = texto(r, "@odata.nextLink");
            pagina = proxima == null ? null : URI.create(proxima);
        }
        return eventos;
    }

    static EventoDeAgenda evento(Map<String, Object> item, ZoneId fuso) {
        boolean diaInteiro = Boolean.TRUE.equals(item.get("isAllDay"));
        String titulo = texto(item, "subject");
        return new EventoDeAgenda(Provedor.MICROSOFT.name(), texto(item, "id"), titulo == null ? "(sem título)" : titulo,
                instante(mapa(item, "start"), diaInteiro, fuso), instante(mapa(item, "end"), diaInteiro, fuso), diaInteiro,
                texto(mapa(item, "location"), "displayName"), texto(mapa(item, "onlineMeeting"), "joinUrl"),
                texto(item, "webLink"));
    }

    /**
     * {@code dateTime} vem sem deslocamento e com 7 casas ({@code 2026-12-14T13:00:00.0000000}), no fuso pedido (UTC).
     * Dia inteiro vale pela data, à meia-noite no fuso da Performa.
     */
    private static Instant instante(Map<String, Object> quando, boolean diaInteiro, ZoneId fuso) {
        LocalDateTime dataHora = LocalDateTime.parse(texto(quando, "dateTime"));
        return diaInteiro ? dataHora.toLocalDate().atStartOfDay(fuso).toInstant() : dataHora.toInstant(ZoneOffset.UTC);
    }

    private String tokenUrl(AppOAuth app) {
        return loginUrl + "/" + locatario(app) + "/oauth2/v2.0/token";
    }

    private static String locatario(AppOAuth app) {
        String t = app.parametros().get("tenant");
        return t == null || t.isBlank() ? "common" : t.trim();
    }

    private static MultiValueMap<String, String> credenciais(AppOAuth app) {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("client_id", app.clientId());
        f.add("client_secret", app.clientSecret());
        f.add("scope", ESCOPOS);
        return f;
    }
}
