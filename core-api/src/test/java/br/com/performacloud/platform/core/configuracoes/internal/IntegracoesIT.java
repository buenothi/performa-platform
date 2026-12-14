package br.com.performacloud.platform.core.configuracoes.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.configuracoes.Integracoes;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/** Integrações: segredo entra, é cifrado, nunca sai pela API e chega decifrado aos módulos. */
@SpringBootTest(properties = "performa.segredos.chave=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
@AutoConfigureMockMvc
class IntegracoesIT {

    private static final String API = "/api/v1/configuracoes/integracoes";

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    Integracoes integracoes;

    @Test
    void segredoFicaCifradoENaoVoltaPelaApi() throws Exception {
        mvc.perform(get(API).with(operador("PERFORMA_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cofreDisponivel").value(true))
                .andExpect(jsonPath("$.integracoes.length()").value(10));

        // Ativar sem a chave obrigatória não pode.
        mvc.perform(put(API + "/ASAAS").with(operador("PERFORMA_ADMIN")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ativa\":true,\"ambiente\":\"SANDBOX\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Para ativar, preencha: Chave de API"));

        mvc.perform(put(API + "/ASAAS").with(operador("PERFORMA_ADMIN")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ativa\":true,\"ambiente\":\"SANDBOX\",\"segredos\":{\"api_key\":\"$aact_chave_secreta_1234\"}}"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("chave_secreta"))))
                .andExpect(jsonPath("$.campos[0].preenchido").value(true))
                .andExpect(jsonPath("$.campos[0].finalDoValor").value("1234"));

        var credenciais = new TenantContext(UUID.randomUUID(), TipoTenant.OPERADOR, "job")
                .executar(() -> integracoes.ativa("ASAAS")).orElseThrow();
        assertThat(credenciais.valores()).containsEntry("api_key", "$aact_chave_secreta_1234");
        assertThat(credenciais.ambiente()).isEqualTo("SANDBOX");

        // Salvar de novo sem mandar o segredo mantém o que está gravado; desligar esconde dos módulos.
        mvc.perform(put(API + "/ASAAS").with(operador("PERFORMA_ADMIN")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ativa\":false,\"ambiente\":\"PRODUCAO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.campos[0].preenchido").value(true));
        assertThat(new TenantContext(UUID.randomUUID(), TipoTenant.OPERADOR, "job")
                .executar(() -> integracoes.ativa("ASAAS"))).isEmpty();

        mvc.perform(put(API + "/EVOLUTION").with(operador("PERFORMA_ADMIN")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ativa\":false,\"ambiente\":\"PRODUCAO\",\"parametros\":{\"url_base\":\"evolution.local\"}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void soAdminMexe() throws Exception {
        mvc.perform(get(API).with(operador("PERFORMA_COMERCIAL"))).andExpect(status().isForbidden());
        mvc.perform(put(API + "/CLICKSIGN").with(operador("PERFORMA_COMERCIAL")).header("If-Match", "\"0\"")
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        mvc.perform(get(API + "/NADA").with(operador("PERFORMA_ADMIN"))).andExpect(status().is4xxClientError());
    }
}
