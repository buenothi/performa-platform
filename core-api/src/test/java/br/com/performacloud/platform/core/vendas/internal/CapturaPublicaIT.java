package br.com.performacloud.platform.core.vendas.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.TENANT_PERFORMA;
import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static br.com.performacloud.platform.core.TokensDeTeste.token;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.shared.TipoTenant;

/** Página pública de captura: lead sem login, origem pelos UTMs, rodízio, sem repetição e proteções contra abuso. */
@SpringBootTest
@AutoConfigureMockMvc
class CapturaPublicaIT {

    private static final String PUBLICO = "/api/v1/publico/leads";
    private static final String LEADS = "/api/v1/vendas/leads";
    private static final String RODIZIO = "/api/v1/vendas/rodizio";

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    private JwtRequestPostProcessor comercial() {
        return token(TENANT_PERFORMA, TipoTenant.OPERADOR, "PERFORMA_COMERCIAL", "u-" + UUID.randomUUID());
    }

    private static String ip() {
        return "203.0.113." + (int) (Math.random() * 250) + "-" + UUID.randomUUID();
    }

    private static String whatsapp() {
        return "1197" + String.format("%07d", (long) (Math.random() * 10_000_000));
    }

    private ResultActions enviar(String ip, String json) throws Exception {
        return mvc.perform(post(PUBLICO).header("X-Performa-Ip-Cliente", ip)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private Map<String, Object> leadComWhatsapp(String numero) throws Exception {
        String corpo = mvc.perform(get(LEADS).param("busca", "Captura").with(operador("PERFORMA_ADMIN")))
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> leads = JsonPath.read(corpo, "$[?(@.whatsapp == '" + numero + "')]");
        return leads.isEmpty() ? null : leads.get(0);
    }

    @Test
    void leadSemLoginEntraNoFunilComOrigemEResponsavelDoRodizio() throws Exception {
        String ana = "u-" + UUID.randomUUID();
        String bruno = "u-" + UUID.randomUUID();
        mvc.perform(put(RODIZIO).with(comercial()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"participantes":[{"id":"%s","nome":"Ana"},{"id":"%s","nome":"Bruno"},{"id":"%s","nome":"Ana"}]}
                        """.formatted(ana, bruno, ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participantes.length()").value(2))
                .andExpect(jsonPath("$.participantes[0].proximo").value(true));

        String ip = ip();
        String primeiro = whatsapp();
        enviar(ip, """
                {"nome":"Captura Joana","whatsapp":"(%s) %s-%s","email":"Joana.%s@Exemplo.com",
                 "utmSource":"instagram","utmMedium":"bio","utmCampaign":"lancamento-dez","utmContent":"reels-1"}
                """.formatted(primeiro.substring(0, 2), primeiro.substring(2, 7), primeiro.substring(7), primeiro))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.mensagem").exists());
        var lead = leadComWhatsapp(primeiro);
        assertThat(lead).isNotNull();
        assertThat(lead).containsEntry("canal", "INSTAGRAM")
                .containsEntry("campanha", "lancamento-dez").containsEntry("estagio", "NOVO")
                .containsEntry("email", "joana." + primeiro + "@exemplo.com").containsEntry("capturado", true);
        assertThat((Map<String, Object>) lead.get("origem"))
                .containsEntry("utmSource", "instagram").containsEntry("utmMedium", "bio")
                .containsEntry("utmContent", "reels-1");
        assertThat((Map<String, Object>) lead.get("responsavel"))
                .containsEntry("id", ana);

        // O próximo vai para o Bruno; sem UTM, o canal é a própria página (Site).
        String segundo = whatsapp();
        enviar(ip, "{\"nome\":\"Captura Pedro\",\"whatsapp\":\"" + segundo + "\"}").andExpect(status().isAccepted());
        var lead2 = leadComWhatsapp(segundo);
        assertThat(lead2).containsEntry("canal", "SITE");
        assertThat((Map<String, Object>) lead2.get("responsavel"))
                .containsEntry("id", bruno);
        mvc.perform(get(RODIZIO).with(comercial()))
                .andExpect(jsonPath("$.participantes[0].proximo").value(true))
                .andExpect(jsonPath("$.participantes[0].ultimoLeadEm").exists());

        // Joana preenche de novo pelo LinkedIn: não cria outro lead, anota na linha do tempo do que já existe.
        enviar(ip, "{\"nome\":\"Joana\",\"whatsapp\":\"" + primeiro + "\",\"utmSource\":\"linkedin\"}")
                .andExpect(status().isAccepted());
        String id = (String) lead.get("id");
        mvc.perform(get(LEADS + "/" + id + "/interacoes").with(operador("PERFORMA_ADMIN")))
                .andExpect(jsonPath("$[0].descricao").value(Matchers.startsWith("Preencheu o formulário de novo (LinkedIn")))
                .andExpect(jsonPath("$[1].tipo").value("CRIACAO"))
                .andExpect(jsonPath("$[1].descricao").value(Matchers.containsString("Responsável pelo rodízio: Ana")));
        String corpo = mvc.perform(get(LEADS).param("busca", "Captura").with(operador("PERFORMA_ADMIN")))
                .andReturn().getResponse().getContentAsString();
        List<Object> mesmos = JsonPath.read(corpo, "$[?(@.whatsapp == '" + primeiro + "')]");
        assertThat(mesmos).hasSize(1);
    }

    @Test
    void campoIscaNaoGravaEDadosRuinsVoltam400() throws Exception {
        String ip = ip();
        String numero = whatsapp();
        enviar(ip, "{\"nome\":\"Captura Robô\",\"whatsapp\":\"" + numero + "\",\"website\":\"http://spam\"}")
                .andExpect(status().isAccepted());
        assertThat(leadComWhatsapp(numero)).isNull();

        enviar(ip, "{\"nome\":\"Captura\",\"whatsapp\":\"\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Informe o WhatsApp com DDD"));
        enviar(ip, "{\"nome\":\"\",\"whatsapp\":\"11999990000\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Informe o nome do lead"));
        enviar(ip, "{\"nome\":\"Captura\",\"whatsapp\":\"123\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void muitosEnviosDoMesmoIpRecebem429() throws Exception {
        String ip = ip();
        for (int i = 0; i < 5; i++) {
            enviar(ip, "{\"nome\":\"x\",\"whatsapp\":\"1\",\"website\":\"isca\"}").andExpect(status().isAccepted());
        }
        enviar(ip, "{\"nome\":\"x\",\"whatsapp\":\"1\",\"website\":\"isca\"}")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        enviar(ip(), "{\"nome\":\"x\",\"whatsapp\":\"1\",\"website\":\"isca\"}").andExpect(status().isAccepted());
    }

    @Test
    void soQuemVendeMexeNoRodizioEApiDoTimeContinuaFechada() throws Exception {
        mvc.perform(get(RODIZIO).with(operador("PERFORMA_TECNICO"))).andExpect(status().isForbidden());
        mvc.perform(put(RODIZIO).with(operador("PERFORMA_FINANCEIRO")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"participantes\":[]}")).andExpect(status().isForbidden());
        mvc.perform(get(LEADS)).andExpect(status().isUnauthorized());
        mvc.perform(get(PUBLICO)).andExpect(status().isUnauthorized());
    }
}
