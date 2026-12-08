package br.com.performacloud.platform.core.catalogo.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.cliente;
import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.BancoDeTeste;

/** Catálogo de serviços: admin cadastra e edita, o resto do time lê, cliente não vê. */
@SpringBootTest
@AutoConfigureMockMvc
class CatalogoIT {

    private static final String API = "/api/v1/catalogo/servicos";

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    @Test
    void adminCadastraEditaEDesativaServico() throws Exception {
        String codigo = "n8n_" + UUID.randomUUID().toString().substring(0, 6);
        String corpo = mvc.perform(post(API).with(operador("PERFORMA_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"%s","nome":"Automação n8n","descricao":"Fluxos com IA","cobranca":"MENSAL",
                                 "valorMensal":890.5,"valorImplantacao":1500}
                                """.formatted(codigo.toUpperCase())))
                .andExpect(status().isCreated())
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.valorMensal").value(890.50))
                .andExpect(jsonPath("$.ativo").value(true))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(corpo, "$.id");

        mvc.perform(post(API).with(operador("PERFORMA_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"%s\",\"nome\":\"Outro\",\"cobranca\":\"MENSAL\",\"valorMensal\":1}".formatted(codigo)))
                .andExpect(status().isConflict());

        mvc.perform(put(API + "/" + id).with(operador("PERFORMA_ADMIN")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"%s","nome":"Automação n8n","cobranca":"POR_USUARIO","valorMensal":49.9,
                                 "valorImplantacao":0,"ativo":false}
                                """.formatted(codigo)))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""))
                .andExpect(jsonPath("$.cobranca").value("POR_USUARIO"))
                .andExpect(jsonPath("$.ativo").value(false));

        mvc.perform(get(API).param("ativos", "true").with(operador("PERFORMA_COMERCIAL")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", Matchers.not(Matchers.hasItem(id))));
        mvc.perform(get(API).with(operador("PERFORMA_COMERCIAL")))
                .andExpect(jsonPath("$[*].id", Matchers.hasItem(id)));
    }

    @Test
    void validaEPermissoes() throws Exception {
        mvc.perform(post(API).with(operador("PERFORMA_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"x y\",\"nome\":\"X\",\"cobranca\":\"MENSAL\",\"valorMensal\":1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(API).with(operador("PERFORMA_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"neg\",\"nome\":\"X\",\"cobranca\":\"MENSAL\",\"valorMensal\":-1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(API).with(operador("PERFORMA_COMERCIAL")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"abc\",\"nome\":\"X\",\"cobranca\":\"MENSAL\",\"valorMensal\":1}"))
                .andExpect(status().isForbidden());
        mvc.perform(get(API).with(cliente(UUID.randomUUID(), "CLIENTE_ADMIN"))).andExpect(status().isForbidden());
    }
}
