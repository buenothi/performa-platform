package br.com.performacloud.platform.core.notificacoes.internal.adaptadores.canais;

import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import br.com.performacloud.platform.core.configuracoes.Integracoes;
import br.com.performacloud.platform.core.notificacoes.internal.aplicacao.Mensageiro;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Canal;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Destino;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Mensagem;

/**
 * Entrega por HTTP em cada canal, com as credenciais de Configurações &gt; Integrações:
 * <ul>
 *   <li>Slack: Incoming Webhook do canal ({@code text} em mrkdwn).</li>
 *   <li>Teams: webhook de um fluxo do Workflows (os conectores do Office 365 foram aposentados), com um Adaptive Card.</li>
 *   <li>WhatsApp oficial: Cloud API da Meta com um modelo aprovado (fora da janela de 24 h a Meta só aceita modelo).</li>
 *   <li>Evolution: {@code /message/sendText/{instancia}} com a API key global.</li>
 * </ul>
 * Resposta 4xx (menos 408 e 429) é falha definitiva: credencial, número ou modelo recusado não melhora com o tempo.
 */
@Component
class MensageiroHttp implements Mensageiro {

    private static final String ABRIR = "Abrir no Service Manager";

    private final Integracoes integracoes;
    private final RestClient http;
    private final String metaUrl;

    MensageiroHttp(Integracoes integracoes,
                   @Value("${performa.notificacoes.meta-url:https://graph.facebook.com/v25.0}") String metaUrl) {
        this.integracoes = integracoes;
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(5));
        fabrica.setReadTimeout(Duration.ofSeconds(15));
        this.http = RestClient.builder().requestFactory(fabrica).build();
        this.metaUrl = metaUrl.replaceAll("/+$", "");
    }

    @Override
    public void enviar(Destino destino, Mensagem m) {
        Map<String, String> c = credenciais(destino.canal());
        switch (destino.canal()) {
            case SLACK -> postar(c.get("webhook_url"), Map.of("text", slack(m)), Map.of());
            case TEAMS -> postar(c.get("webhook_url"), teams(m), Map.of());
            case WHATSAPP_OFICIAL -> whatsappOficial(c, destino.para(), m);
            case EVOLUTION -> evolution(c, destino.para(), m);
        }
    }

    private Map<String, String> credenciais(Canal canal) {
        return integracoes.ativa(canal.name())
                .map(Integracoes.Credenciais::valores)
                .orElseThrow(() -> new FalhaNoEnvio("A integração " + canal.nome()
                        + " não está ativa. Ligue-a em Configurações > Integrações.", true));
    }

    // ---- Formatos ----

    static String slack(Mensagem m) {
        StringBuilder s = new StringBuilder("*").append(escaparSlack(m.titulo())).append("*");
        if (!m.texto().isEmpty()) {
            s.append('\n').append(escaparSlack(m.texto()));
        }
        if (m.link() != null) {
            s.append("\n<").append(m.link()).append('|').append(ABRIR).append('>');
        }
        return s.toString();
    }

    private static String escaparSlack(String t) {
        return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static Map<String, Object> teams(Mensagem m) {
        List<Map<String, Object>> corpo = new java.util.ArrayList<>();
        corpo.add(Map.of("type", "TextBlock", "text", m.titulo(), "weight", "Bolder", "size", "Medium", "wrap", true));
        if (!m.texto().isEmpty()) {
            corpo.add(Map.of("type", "TextBlock", "text", m.texto().replace("\n", "\n\n"), "wrap", true));
        }
        Map<String, Object> cartao = new LinkedHashMap<>();
        cartao.put("$schema", "http://adaptivecards.io/schemas/adaptive-card.json");
        cartao.put("type", "AdaptiveCard");
        cartao.put("version", "1.4");
        cartao.put("body", corpo);
        if (m.link() != null) {
            cartao.put("actions", List.of(Map.of("type", "Action.OpenUrl", "title", ABRIR, "url", m.link())));
        }
        return Map.of("type", "message", "attachments",
                List.of(Map.of("contentType", "application/vnd.microsoft.card.adaptive", "content", cartao)));
    }

    /** Parâmetro de modelo da Meta: sem quebra de linha, tabulação nem mais de 4 espaços seguidos. */
    static String parametroMeta(String t) {
        return t.strip().replaceAll("\\s*\\n\\s*", " · ").replaceAll("\\t", " ").replaceAll(" {2,}", " ");
    }

    static String textoSimples(Mensagem m) {
        StringBuilder s = new StringBuilder("*").append(m.titulo()).append("*");
        if (!m.texto().isEmpty()) {
            s.append('\n').append(m.texto());
        }
        if (m.link() != null) {
            s.append('\n').append(m.link());
        }
        return s.toString();
    }

    // ---- WhatsApp ----

    private void whatsappOficial(Map<String, String> c, String para, Mensagem m) {
        String modelo = c.get("modelo_alerta");
        if (modelo == null || modelo.isBlank()) {
            throw new FalhaNoEnvio("Falta o modelo de mensagem dos alertas em Integrações > WhatsApp oficial: a Meta só "
                    + "aceita modelo aprovado para começar uma conversa.", true);
        }
        String corpo = m.texto() + (m.link() == null ? "" : " " + m.link());
        Map<String, Object> body = Map.of(
                "messaging_product", "whatsapp",
                "to", para,
                "type", "template",
                "template", Map.of(
                        "name", modelo,
                        "language", Map.of("code", c.getOrDefault("idioma_modelo", "pt_BR")),
                        "components", List.of(Map.of("type", "body", "parameters", List.of(
                                Map.of("type", "text", "text", parametroMeta(m.titulo())),
                                Map.of("type", "text", "text", parametroMeta(corpo.isBlank() ? "-" : corpo)))))));
        postar(metaUrl + "/" + c.get("phone_number_id") + "/messages", body,
                Map.of("Authorization", "Bearer " + c.get("access_token")));
    }

    private void evolution(Map<String, String> c, String para, Mensagem m) {
        String instancia = c.get("instancia_padrao");
        if (instancia == null || instancia.isBlank()) {
            throw new FalhaNoEnvio("Falta a instância padrão em Integrações > Evolution API.", true);
        }
        postar(c.get("url_base") + "/message/sendText/" + instancia, Map.of("number", para, "text", textoSimples(m)),
                Map.of("apikey", c.get("api_key")));
    }

    // ---- HTTP ----

    private void postar(String url, Object corpo, Map<String, String> cabecalhos) {
        try {
            http.post().uri(url).contentType(MediaType.APPLICATION_JSON)
                    .headers(h -> cabecalhos.forEach(h::set))
                    .body(corpo)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            HttpStatusCode s = e.getStatusCode();
            boolean temporaria = s.is5xxServerError() || s.value() == 408 || s.value() == 429;
            throw new FalhaNoEnvio("O canal respondeu " + s.value() + resumo(e.getResponseBodyAsString()), !temporaria);
        } catch (ResourceAccessException e) {
            throw new FalhaNoEnvio(e.getCause() instanceof SocketTimeoutException
                    ? "O canal não respondeu a tempo" : "Não foi possível conectar ao canal", false);
        } catch (IllegalArgumentException e) {
            throw new FalhaNoEnvio("Endereço do canal inválido", true);
        }
    }

    private static String resumo(String corpo) {
        if (corpo == null || corpo.isBlank()) {
            return "";
        }
        String t = corpo.replaceAll("\\s+", " ").strip();
        return ": " + (t.length() > 300 ? t.substring(0, 300) + "…" : t);
    }
}
