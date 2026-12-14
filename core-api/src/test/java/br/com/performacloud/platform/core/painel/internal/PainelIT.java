package br.com.performacloud.platform.core.painel.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import br.com.performacloud.platform.core.TokensDeTeste;
import br.com.performacloud.platform.core.shared.TipoTenant;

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

    @Test
    void quemCadastraViraResponsavelEDaParaTrocar() throws Exception {
        String ana = UUID.randomUUID().toString();
        String body = mvc.perform(post("/api/v1/empresas")
                        .with(TokensDeTeste.token(TokensDeTeste.TENANT_PERFORMA, TipoTenant.OPERADOR, "PERFORMA_COMERCIAL", ana))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"" + DocumentosDeTeste.cnpj() + "\",\"razaoSocial\":\"Painel Responsável Ltda\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.responsavelId").value(ana))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(body, "$.id"));
        int versao = JsonPath.read(body, "$.versao");

        String bruno = UUID.randomUUID().toString();
        mvc.perform(put("/api/v1/empresas/" + id + "/responsavel").with(operador("PERFORMA_COMERCIAL"))
                        .header("If-Match", "\"" + versao + "\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"responsavelId\":\"" + bruno + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responsavelId").value(bruno));

        mvc.perform(get("/api/v1/painel").with(operador("PERFORMA_TECNICO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limites.diasParada").value(14))
                .andExpect(jsonPath("$.empresas[?(@.id == '" + id + "')].responsavelId", contains(bruno)));

        mvc.perform(get("/api/v1/empresas/" + id + "/historico").with(operador("PERFORMA_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.acao == 'RESPONSAVEL_ALTERADO')]").isNotEmpty());
    }

    @Test
    void numerosDoPeriodoEReceitaSoParaQuemPode() throws Exception {
        criar("Painel Números Ltda", "[]", null);

        mvc.perform(get("/api/v1/painel/numeros?dias=30").with(operador("PERFORMA_TECNICO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dias").value(30))
                .andExpect(jsonPath("$.entradasPorEstagio.LEAD", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.pendencias.sede", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.contratos.ativos").isNumber())
                .andExpect(jsonPath("$.receita", nullValue()));

        mvc.perform(get("/api/v1/painel/numeros?dias=90").with(operador("PERFORMA_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receita.mensalContratada").isNumber());

        mvc.perform(get("/api/v1/painel/numeros?dias=5").with(operador("PERFORMA_ADMIN")))
                .andExpect(status().isBadRequest());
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
