package br.com.performacloud.platform.core.painel.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.DocumentosDeTeste;

/** Painel do time: pendências por empresa a partir de Clientes e Contatos. */
@SpringBootTest
@AutoConfigureMockMvc
class PainelIT {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    private static final String SEDE = """
            {"tipo":"SEDE","cep":"01310-100","logradouro":"Avenida Paulista","numero":"1000",
             "bairro":"Bela Vista","municipio":"São Paulo","codigoIbge":"3550308","uf":"SP"}""";

    @Test
    void mostraPendenciasEComQuemEstaCadaEmpresa() throws Exception {
        UUID incompleta = criar("Painel Incompleta Ltda", "[]", null);
        UUID pronta = criar("Painel Pronta Ltda", "[" + SEDE + "]", 8);
        mvc.perform(post("/api/v1/empresas/" + pronta + "/contatos").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Ana Lima\",\"email\":\"ana@exemplo.com.br\",\"papeis\":[\"FOCAL\",\"SIGNATARIO\"]}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/painel").with(operador("PERFORMA_TECNICO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.empresas[?(@.id == '" + incompleta + "')].pendencias[*]",
                        contains("sede", "usuarios", "focal", "signatario")))
                .andExpect(jsonPath("$.empresas[?(@.id == '" + incompleta + "')].comQuem", contains("CLIENTE")))
                .andExpect(jsonPath("$.empresas[?(@.id == '" + incompleta + "')].proximoPasso", contains("COMPLETAR_CADASTRO")))
                .andExpect(jsonPath("$.empresas[?(@.id == '" + pronta + "')].pendencias[*]", empty()))
                .andExpect(jsonPath("$.empresas[?(@.id == '" + pronta + "')].comQuem", contains("TIME")))
                .andExpect(jsonPath("$.empresas[?(@.id == '" + pronta + "')].proximoPasso", contains("AVANCAR_ESTAGIO")))
                .andExpect(jsonPath("$.porEstagio.LEAD").isNumber());
    }

    @Test
    void clienteNaoVeOPainel() throws Exception {
        mvc.perform(get("/api/v1/painel").with(br.com.performacloud.platform.core.TokensDeTeste.cliente(UUID.randomUUID(), "CLIENTE_ADMIN")))
                .andExpect(status().isForbidden());
    }

    private UUID criar(String razaoSocial, String enderecos, Integer qtdUsuarios) throws Exception {
        String body = mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"" + DocumentosDeTeste.cnpj() + "\",\"razaoSocial\":\"" + razaoSocial
                                + "\",\"qtdUsuarios\":" + qtdUsuarios + ",\"enderecos\":" + enderecos + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }
}
