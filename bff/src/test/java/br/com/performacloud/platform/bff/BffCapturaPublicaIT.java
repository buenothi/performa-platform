package br.com.performacloud.platform.bff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.sun.net.httpserver.HttpServer;

/** Smart Cloud com a captura pública ligada: página e formulário sem login, o resto continua fechado. */
@SpringBootTest(properties = {"BFF_CLIENT_SECRET=segredo-de-teste", "performa.bff.captura-publica=true"})
@AutoConfigureMockMvc
@Import(BffSegurancaIT.Redis.class)
class BffCapturaPublicaIT {

    private static final Map<String, String> RECEBIDO = new ConcurrentHashMap<>();
    private static final HttpServer CORE = iniciarCore();

    private static HttpServer iniciarCore() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/", troca -> {
                RECEBIDO.put("caminho", troca.getRequestURI().getPath());
                RECEBIDO.put("ip", String.valueOf(troca.getRequestHeaders().getFirst("X-Performa-Ip-Cliente")));
                RECEBIDO.put("cookie", String.valueOf(troca.getRequestHeaders().getFirst("Cookie")));
                RECEBIDO.put("authorization", String.valueOf(troca.getRequestHeaders().getFirst("Authorization")));
                RECEBIDO.put("corpo", new String(troca.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] resposta = "{\"mensagem\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
                troca.getResponseHeaders().add("Content-Type", "application/json");
                troca.sendResponseHeaders(202, resposta.length);
                troca.getResponseBody().write(resposta);
                troca.close();
            });
            s.start();
            return s;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void coreApi(DynamicPropertyRegistry registry) {
        String url = "http://127.0.0.1:" + CORE.getAddress().getPort();
        registry.add("performa.bff.core-api-url", () -> url);
        registry.add("CORE_API_URL", () -> url);
        // O mesmo servidor faz o papel do app Angular (nginx): o que importa é a página chegar lá sem pedir login.
        registry.add("performa.bff.web-url", () -> url);
    }

    @AfterAll
    static void parar() {
        CORE.stop(0);
    }

    @BeforeEach
    void limpar() {
        RECEBIDO.clear();
    }

    @Autowired
    MockMvc mvc;

    @Test
    void formularioPublicoVaiParaACoreSemSessaoECsrfComOIpDoCloudflare() throws Exception {
        mvc.perform(post("/api/v1/publico/leads").contentType(MediaType.APPLICATION_JSON)
                        .header("CF-Connecting-IP", "198.51.100.7")
                        .header("X-Performa-Ip-Cliente", "1.1.1.1")
                        .content("{\"nome\":\"Ana\",\"whatsapp\":\"11999998888\"}"))
                .andExpect(status().isAccepted());
        assertThat(RECEBIDO).containsEntry("caminho", "/api/v1/publico/leads").containsEntry("ip", "198.51.100.7")
                .containsEntry("authorization", "null").containsEntry("cookie", "null");
        assertThat(RECEBIDO.get("corpo")).contains("Ana");
    }

    @Test
    void quemEstaLogadoNaoLevaOTokenParaORotaPublica() throws Exception {
        mvc.perform(post("/api/v1/publico/leads").with(oidcLogin()).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isAccepted());
        assertThat(RECEBIDO).containsEntry("authorization", "null");
    }

    /**
     * Status da página pedida sem sessão. Se a segurança deixou passar, o pedido vai ao app Angular (aqui, o servidor
     * de mentira); um erro nesse repasse também prova que não houve redirecionamento ao login, que nunca lança.
     */
    private int statusSemLogin(String caminho) {
        try {
            return mvc.perform(get(caminho)).andReturn().getResponse().getStatus();
        } catch (Exception repasseFalhou) {
            return 0;
        }
    }

    @Test
    void paginaDeCapturaNaoPedeLoginMasOPortalSim() throws Exception {
        assertThat(statusSemLogin("/conhecer")).isNotIn(302, 401, 403);
        assertThat(statusSemLogin("/main-ABC123.js")).isNotIn(302, 401, 403);
        mvc.perform(get("/contratos"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/oauth2/authorization/performa"));
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/publico/leads")).andExpect(status().isUnauthorized());
    }
}
