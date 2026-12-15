package br.com.performacloud.platform.core.notificacoes.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.DocumentosDeTeste;
import br.com.performacloud.platform.core.contratos.StatusDoContratoAlterado;
import br.com.performacloud.platform.core.notificacoes.internal.aplicacao.FilaDeEnvios;
import br.com.performacloud.platform.core.notificacoes.internal.aplicacao.LembreteService;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/**
 * Alertas de ponta a ponta: evento de outro módulo → regra → fila → canal (um servidor HTTP local faz o papel do
 * Slack, do Teams e da Evolution).
 */
@SpringBootTest(properties = {"performa.segredos.chave=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "performa.notificacoes.agendamento=false"})
@AutoConfigureMockMvc
class NotificacoesIT {

    private static final String API = "/api/v1/notificacoes";
    private static final TenantContext SISTEMA = new TenantContext(new UUID(0, 0), TipoTenant.OPERADOR, "sistema");

    private static HttpServer servidor;
    private static final List<Map<String, String>> RECEBIDOS = new CopyOnWriteArrayList<>();
    private static final Map<String, Integer> RESPOSTA = new ConcurrentHashMap<>();

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @BeforeAll
    static void canais() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", troca -> {
            String corpo = new String(troca.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String caminho = troca.getRequestURI().getPath();
            RECEBIDOS.add(Map.of("caminho", caminho, "corpo", corpo,
                    "apikey", String.valueOf(troca.getRequestHeaders().getFirst("apikey"))));
            int codigo = RESPOSTA.getOrDefault(caminho, 200);
            byte[] r = (codigo == 200 ? "ok" : "no_service").getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(codigo, r.length);
            troca.getResponseBody().write(r);
            troca.close();
        });
        servidor.start();
        RESPOSTA.put("/teams-quebrado", 404);
    }

    @AfterAll
    static void parar() {
        servidor.stop(0);
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    FilaDeEnvios fila;
    @Autowired
    LembreteService lembretes;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    ApplicationEventPublisher eventos;
    @Autowired
    TransactionTemplate transacao;

    private String base() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    @Test
    void empresaSuspensaViraAlertaNoSlack() throws Exception {
        integracao("SLACK", "{\"ativa\":true,\"segredos\":{\"webhook_url\":\"" + base() + "/slack\"}}");
        regra("EMPRESA_SUSPENSA_OU_ENCERRADA", "{\"ativa\":true,\"destinos\":[{\"canal\":\"SLACK\"}]}");

        String razao = "Alerta Suspensa " + UUID.randomUUID().toString().substring(0, 8) + " Ltda";
        UUID empresa = criarEmpresa(razao);
        mvc.perform(post("/api/v1/empresas/" + empresa + "/acoes/mudar-estagio").with(operador("PERFORMA_COMERCIAL"))
                        .header("If-Match", "\"0\"").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estagio\":\"SUSPENSO\",\"motivo\":\"Inadimplência\"}"))
                .andExpect(status().isOk());

        UUID envio = esperarEnvio(razao + " foi suspensa");
        RECEBIDOS.clear();
        SISTEMA.executar(() -> fila.entregar(envio));

        assertThat(RECEBIDOS).hasSize(1);
        assertThat(RECEBIDOS.get(0).get("caminho")).isEqualTo("/slack");
        assertThat(RECEBIDOS.get(0).get("corpo")).contains(razao + " foi suspensa", "Motivo: Inadimplência",
                "/empresas/" + empresa);
        mvc.perform(get(API + "/envios").param("status", "ENVIADO").param("limite", "200").with(operador("PERFORMA_ADMIN")))
                .andExpect(jsonPath("$[?(@.id == '" + envio + "')].tentativas").value(1));
    }

    @Test
    void leadDaPaginaPublicaAvisaOTime() throws Exception {
        integracao("SLACK", "{\"ativa\":true,\"segredos\":{\"webhook_url\":\"" + base() + "/slack\"}}");
        regra("LEAD_RECEBIDO", "{\"ativa\":true,\"destinos\":[{\"canal\":\"SLACK\"}]}");

        String nome = "Alerta Lead " + UUID.randomUUID().toString().substring(0, 8);
        String whatsapp = "1196" + String.format("%07d", (long) (Math.random() * 10_000_000));
        // Sem token: é a página pública do Smart Cloud.
        mvc.perform(post("/api/v1/publico/leads").header("X-Performa-Ip-Cliente", "alerta-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"" + nome + "\",\"whatsapp\":\"" + whatsapp
                                + "\",\"utmSource\":\"facebook\",\"utmCampaign\":\"dezembro\"}"))
                .andExpect(status().isAccepted());

        UUID envio = esperarEnvio("Lead novo: " + nome);
        RECEBIDOS.clear();
        SISTEMA.executar(() -> fila.entregar(envio));
        assertThat(RECEBIDOS.get(0).get("corpo")).contains("Veio por Facebook, campanha dezembro", "/vendas/leads/");
    }

    @Test
    void aceiteDoClienteAlertaMesmoComContextoDeCliente() throws Exception {
        integracao("SLACK", "{\"ativa\":true,\"segredos\":{\"webhook_url\":\"" + base() + "/slack\"}}");
        regra("CONTRATO_ACEITO", "{\"ativa\":true,\"destinos\":[{\"canal\":\"SLACK\"}]}");

        UUID empresa = UUID.randomUUID();
        String numero = "T-" + UUID.randomUUID().toString().substring(0, 6);
        // O aceite acontece no Smart Cloud: quem publica é o cliente, que não enxerga as tabelas de notificações.
        new TenantContext(empresa, TipoTenant.CLIENTE, "cliente").executar(() -> transacao.execute(s -> {
            eventos.publishEvent(new StatusDoContratoAlterado(UUID.randomUUID(), empresa, UUID.randomUUID(), numero,
                    "AGUARDANDO_ASSINATURA", "ASSINADO", "cliente", TipoTenant.CLIENTE, Instant.now()));
            return null;
        }));

        esperarEnvio("Contrato " + numero + " aceito");
    }

    @Test
    void testeDeCanalMostraOErroDoCanal() throws Exception {
        integracao("TEAMS", "{\"ativa\":true,\"segredos\":{\"webhook_url\":\"" + base() + "/teams-quebrado\"}}");
        mvc.perform(post(API + "/teste").with(operador("PERFORMA_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"canal\":\"TEAMS\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value("O canal respondeu 404: no_service"));

        integracao("EVOLUTION", "{\"ativa\":true,\"parametros\":{\"url_base\":\"" + base()
                + "/evo\",\"instancia_padrao\":\"performa\"},\"segredos\":{\"api_key\":\"chave-evolution-123\"}}");
        RECEBIDOS.clear();
        mvc.perform(post(API + "/teste").with(operador("PERFORMA_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"canal\":\"EVOLUTION\",\"para\":\"+55 11 98765-4321\"}"))
                .andExpect(status().isNoContent());
        assertThat(RECEBIDOS).singleElement().satisfies(r -> {
            assertThat(r.get("caminho")).isEqualTo("/evo/message/sendText/performa");
            assertThat(r.get("apikey")).isEqualTo("chave-evolution-123");
            assertThat(r.get("corpo")).contains("\"number\":\"5511987654321\"");
        });

        mvc.perform(post(API + "/teste").with(operador("PERFORMA_COMERCIAL")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"canal\":\"SLACK\"}")).andExpect(status().isForbidden());
    }

    @Test
    void lembreteNaHoraVaiParaAFila() throws Exception {
        UUID empresa = criarEmpresa("Lembrete " + UUID.randomUUID().toString().substring(0, 8) + " Ltda");
        String texto = "Ligar para o financeiro " + UUID.randomUUID();
        String body = mvc.perform(post(API + "/lembretes").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empresaId\":\"" + empresa + "\",\"texto\":\"" + texto + "\",\"quando\":\""
                                + Instant.now().plusSeconds(3600) + "\",\"canal\":\"EVOLUTION\",\"para\":\"5511987654321\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AGENDADO"))
                .andExpect(jsonPath("$.destino.descricao").value("WhatsApp (Evolution) +5511…4321"))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(body, "$.id"));

        mvc.perform(get(API + "/lembretes").param("empresaId", empresa.toString()).with(operador("PERFORMA_TECNICO")))
                .andExpect(jsonPath("$[0].texto").value(texto));
        mvc.perform(get(API + "/alertas").with(operador("PERFORMA_COMERCIAL"))).andExpect(status().isForbidden());

        SISTEMA.executar(() -> jdbc.sql("update notificacoes.lembrete set quando = now() - interval '1 minute' where id = :id")
                .param("id", id).update());
        SISTEMA.executar(lembretes::dispararVencidos);

        esperarEnvio("Lembrete: Lembrete ");
        mvc.perform(post(API + "/lembretes/" + id + "/cancelar").with(operador("PERFORMA_COMERCIAL")))
                .andExpect(status().isConflict());
    }

    @Test
    void regraLigadaSemDestinoERecusada() throws Exception {
        String versao = versaoDaRegra("RESUMO_DIARIO");
        mvc.perform(put(API + "/alertas/RESUMO_DIARIO").with(operador("PERFORMA_ADMIN")).header("If-Match", versao)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ativa\":true,\"destinos\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Para ligar o alerta, escolha pelo menos um destino"));
        mvc.perform(put(API + "/alertas/RESUMO_DIARIO").with(operador("PERFORMA_ADMIN")).header("If-Match", "\"999\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ativa\":false}"))
                .andExpect(status().isPreconditionFailed());
    }

    // ---- Apoio ----

    private void integracao(String tipo, String corpo) throws Exception {
        String lista = mvc.perform(get("/api/v1/configuracoes/integracoes").with(operador("PERFORMA_ADMIN")))
                .andReturn().getResponse().getContentAsString();
        List<Integer> versoes = JsonPath.read(lista, "$.integracoes[?(@.tipo == '" + tipo + "')].versao");
        mvc.perform(put("/api/v1/configuracoes/integracoes/" + tipo).with(operador("PERFORMA_ADMIN"))
                        .header("If-Match", "\"" + versoes.get(0) + "\"").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.replace("{\"ativa\"", "{\"ambiente\":\"PRODUCAO\",\"ativa\"")))
                .andExpect(status().isOk());
    }

    private void regra(String tipo, String corpo) throws Exception {
        mvc.perform(put(API + "/alertas/" + tipo).with(operador("PERFORMA_ADMIN")).header("If-Match", versaoDaRegra(tipo))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk());
    }

    private String versaoDaRegra(String tipo) throws Exception {
        String lista = mvc.perform(get(API + "/alertas").with(operador("PERFORMA_ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Integer> versoes = JsonPath.read(lista, "$.regras[?(@.tipo == '" + tipo + "')].versao");
        return "\"" + versoes.get(0) + "\"";
    }

    private UUID criarEmpresa(String razaoSocial) throws Exception {
        String body = mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"" + DocumentosDeTeste.cnpj() + "\",\"razaoSocial\":\"" + razaoSocial + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    /** Os eventos chegam depois do commit; espera o envio aparecer no histórico. */
    private UUID esperarEnvio(String inicioDoTitulo) throws Exception {
        for (int i = 0; i < 50; i++) {
            String lista = mvc.perform(get(API + "/envios").param("limite", "200").with(operador("PERFORMA_ADMIN")))
                    .andReturn().getResponse().getContentAsString();
            List<Map<String, Object>> envios = JsonPath.read(lista, "$[*]");
            List<String> ids = envios.stream().filter(e -> String.valueOf(e.get("titulo")).startsWith(inicioDoTitulo))
                    .map(e -> String.valueOf(e.get("id"))).toList();
            if (!ids.isEmpty()) {
                return UUID.fromString(ids.get(0));
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Nenhum envio com título começando por: " + inicioDoTitulo);
    }
}
