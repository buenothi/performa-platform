package br.com.performacloud.platform.core.agenda.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.TENANT_PERFORMA;
import static br.com.performacloud.platform.core.TokensDeTeste.cliente;
import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static br.com.performacloud.platform.core.TokensDeTeste.token;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.UriComponentsBuilder;

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.agenda.internal.adaptadores.provedores.ServidorFalso;
import br.com.performacloud.platform.core.agenda.internal.adaptadores.provedores.ServidorFalso.Resposta;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/**
 * Conectar o Google Agenda de ponta a ponta, com um Google falso: o administrador liga a integração, a pessoa conecta,
 * volta do OAuth, vê os eventos, o token é renovado sozinho, um acesso revogado pede reconexão e desconectar apaga.
 */
@SpringBootTest(properties = {
        "performa.segredos.chave=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "performa.agenda.url-do-service-manager=https://manager.teste"})
@AutoConfigureMockMvc
class AgendaIT {

    private static final String API = "/api/v1/agenda";
    private static final ServidorFalso GOOGLE = new ServidorFalso();
    private static final AtomicBoolean REVOGADO = new AtomicBoolean();

    static {
        GOOGLE.rota("/token", p -> {
            if ("refresh_token".equals(p.formulario().get("grant_type"))) {
                return REVOGADO.get() ? new Resposta(400, "{\"error\":\"invalid_grant\"}")
                        : new Resposta(200, "{\"access_token\":\"at-renovado\",\"expires_in\":3600}");
            }
            if (!"codigo-bom".equals(p.formulario().get("code")) || p.formulario().get("code_verifier") == null) {
                return new Resposta(400, "{\"error\":\"invalid_grant\"}");
            }
            return new Resposta(200, "{\"access_token\":\"at-1\",\"refresh_token\":\"rt-segredo-1\",\"expires_in\":3600,\"scope\":\"openid email\"}");
        });
        GOOGLE.rota("/userinfo", p -> new Resposta(200, "{\"email\":\"thiago@gmail.com\"}"));
        GOOGLE.rota("/revoke", p -> new Resposta(200, ""));
        GOOGLE.rota("/calendar/calendars/primary/events", p -> new Resposta(200, """
                {"items":[
                  {"id":"2","status":"confirmed","summary":"Follow-up Alfa","start":{"dateTime":"2026-12-15T14:00:00Z"},"end":{"dateTime":"2026-12-15T14:30:00Z"}},
                  {"id":"1","status":"confirmed","summary":"Diagnóstico Silva","start":{"dateTime":"2026-12-14T13:00:00Z"},"end":{"dateTime":"2026-12-14T14:00:00Z"}}
                ]}"""));
    }

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
        registry.add("performa.agenda.google.autorizacao-url", () -> GOOGLE.base() + "/auth");
        registry.add("performa.agenda.google.token-url", () -> GOOGLE.base() + "/token");
        registry.add("performa.agenda.google.revogacao-url", () -> GOOGLE.base() + "/revoke");
        registry.add("performa.agenda.google.usuario-url", () -> GOOGLE.base() + "/userinfo");
        registry.add("performa.agenda.google.api-url", () -> GOOGLE.base() + "/calendar");
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Test
    void conectaVeEventosRenovaEDesconecta() throws Exception {
        ligarGoogle();
        String ana = "ana-" + UUID.randomUUID();
        JwtRequestPostProcessor comoAna = token(TENANT_PERFORMA, TipoTenant.OPERADOR, "PERFORMA_COMERCIAL", ana);

        mvc.perform(get(API + "/conexoes").with(comoAna))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provedores[?(@.provedor=='GOOGLE')].disponivel").value(true))
                .andExpect(jsonPath("$.provedores[?(@.provedor=='GOOGLE')].enderecoDeRetorno")
                        .value("https://manager.teste/api/v1/agenda/retorno/google"))
                .andExpect(jsonPath("$.provedores[?(@.provedor=='GOOGLE')].conexao").value((Object) null));

        String state = conectar(comoAna);

        // Outra pessoa não consegue usar o link de conexão da Ana (e o link morre na tentativa).
        String outro = conectar(comoAna);
        mvc.perform(get(API + "/retorno/google").param("code", "codigo-bom").param("state", outro).with(operador("PERFORMA_TECNICO")))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/agenda?provedor=google&conexao=erro&motivo=AUTORIZACAO_INVALIDA"));

        mvc.perform(get(API + "/retorno/google").param("code", "codigo-bom").param("state", state).with(comoAna))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/agenda?provedor=google&conexao=ok"));
        // Uso único.
        mvc.perform(get(API + "/retorno/google").param("code", "codigo-bom").param("state", state).with(comoAna))
                .andExpect(header().string("Location", "/agenda?provedor=google&conexao=erro&motivo=AUTORIZACAO_INVALIDA"));

        mvc.perform(get(API + "/conexoes").with(comoAna))
                .andExpect(jsonPath("$.provedores[?(@.provedor=='GOOGLE')].conexao.conta").value("thiago@gmail.com"))
                .andExpect(jsonPath("$.provedores[?(@.provedor=='GOOGLE')].conexao.situacao").value("ATIVA"));
        // Os tokens ficam cifrados no banco.
        String refreshGravado = comoOperador(() -> jdbc.sql("select refresh_token from agenda.conexao where usuario_id = :u")
                .param("u", ana).query(String.class).single());
        assertThat(refreshGravado).startsWith("v1:").doesNotContain("rt-segredo-1");

        mvc.perform(get(API + "/eventos").param("de", "2026-12-14T03:00:00Z").param("ate", "2026-12-21T03:00:00Z").with(comoAna))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventos.length()").value(2))
                .andExpect(jsonPath("$.eventos[0].titulo").value("Diagnóstico Silva"))
                .andExpect(jsonPath("$.eventos[0].provedor").value("GOOGLE"))
                .andExpect(jsonPath("$.avisos.length()").value(0));

        // Access token vencido: renova com o refresh token antes de ler.
        vencerAccessToken(ana);
        int renovacoes = renovacoes();
        mvc.perform(get(API + "/eventos").param("de", "2026-12-14T03:00:00Z").param("ate", "2026-12-21T03:00:00Z").with(comoAna))
                .andExpect(jsonPath("$.eventos.length()").value(2));
        assertThat(renovacoes()).isEqualTo(renovacoes + 1);
        assertThat(GOOGLE.pedidosEm("/calendar/calendars/primary/events").getLast().cabecalhos())
                .containsEntry("authorization", "Bearer at-renovado");

        // A pessoa tirou o acesso no Google: a agenda vira aviso e a conexão pede reconexão.
        REVOGADO.set(true);
        try {
            vencerAccessToken(ana);
            mvc.perform(get(API + "/eventos").param("de", "2026-12-14T03:00:00Z").param("ate", "2026-12-21T03:00:00Z").with(comoAna))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.eventos.length()").value(0))
                    .andExpect(jsonPath("$.avisos[0].motivo").value("RECONECTAR"))
                    .andExpect(jsonPath("$.avisos[0].conta").value("thiago@gmail.com"));
            mvc.perform(get(API + "/conexoes").with(comoAna))
                    .andExpect(jsonPath("$.provedores[?(@.provedor=='GOOGLE')].conexao.situacao").value("RECONECTAR"));
        } finally {
            REVOGADO.set(false);
        }

        mvc.perform(delete(API + "/conexoes/google").with(comoAna)).andExpect(status().isNoContent());
        mvc.perform(delete(API + "/conexoes/google").with(comoAna)).andExpect(status().isNotFound());
        mvc.perform(get(API + "/conexoes").with(comoAna))
                .andExpect(jsonPath("$.provedores[?(@.provedor=='GOOGLE')].conexao").value((Object) null));
    }

    @Test
    void cancelarNoGoogleVoltaComAviso() throws Exception {
        mvc.perform(get(API + "/retorno/google").param("error", "access_denied").param("state", "x").with(operador("PERFORMA_ADMIN")))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/agenda?provedor=google&conexao=erro&motivo=CANCELADA"));
    }

    @Test
    void intervaloGrandeDemaisEhRecusado() throws Exception {
        mvc.perform(get(API + "/eventos").param("de", "2026-01-01T00:00:00Z").param("ate", "2026-12-31T00:00:00Z")
                        .with(operador("PERFORMA_ADMIN")))
                .andExpect(status().isBadRequest());
        mvc.perform(get(API + "/eventos").param("de", "2026-01-02T00:00:00Z").param("ate", "2026-01-01T00:00:00Z")
                        .with(operador("PERFORMA_ADMIN")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void clienteNaoUsaAgenda() throws Exception {
        mvc.perform(get(API + "/conexoes").with(cliente(UUID.randomUUID(), "CLIENTE_ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(get(API + "/conexoes/yahoo").with(operador("PERFORMA_ADMIN"))).andExpect(status().is4xxClientError());
    }

    /** Liga o Google Agenda em Configurações > Integrações, como o administrador faria. */
    private void ligarGoogle() throws Exception {
        String lista = mvc.perform(get("/api/v1/configuracoes/integracoes").with(operador("PERFORMA_ADMIN")))
                .andReturn().getResponse().getContentAsString();
        Number versao = JsonPath.<java.util.List<Number>>read(lista, "$.integracoes[?(@.tipo=='GOOGLE_AGENDA')].versao").get(0);
        mvc.perform(put("/api/v1/configuracoes/integracoes/GOOGLE_AGENDA").with(operador("PERFORMA_ADMIN"))
                        .header("If-Match", "\"" + versao + "\"").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ativa":true,"ambiente":"PRODUCAO","parametros":{"client_id":"cliente-123.apps.googleusercontent.com"},
                                 "segredos":{"client_secret":"GOCSPX-segredo"}}"""))
                .andExpect(status().isOk());
    }

    private String conectar(JwtRequestPostProcessor quem) throws Exception {
        String corpo = mvc.perform(post(API + "/conexoes/google").with(quem))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(corpo, "$.url");
        assertThat(url).startsWith(GOOGLE.base() + "/auth?").contains("client_id=cliente-123.apps.googleusercontent.com")
                .contains("code_challenge=").contains("redirect_uri=https%3A%2F%2Fmanager.teste%2Fapi%2Fv1%2Fagenda%2Fretorno%2Fgoogle");
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("state");
    }

    private void vencerAccessToken(String usuario) {
        comoOperador(() -> jdbc.sql("update agenda.conexao set access_token_expira_em = now() - interval '1 hour' where usuario_id = :u")
                .param("u", usuario).update());
    }

    private int renovacoes() {
        return (int) GOOGLE.pedidosEm("/token").stream().filter(p -> "refresh_token".equals(p.formulario().get("grant_type"))).count();
    }

    private static <T> T comoOperador(java.util.function.Supplier<T> acao) {
        return new TenantContext(TENANT_PERFORMA, TipoTenant.OPERADOR, "teste").executar(acao);
    }
}
