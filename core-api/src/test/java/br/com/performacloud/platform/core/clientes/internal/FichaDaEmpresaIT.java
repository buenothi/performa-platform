package br.com.performacloud.platform.core.clientes.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.cliente;
import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.DocumentosDeTeste;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/** Ficha completa: inscrições, porte, origem, endereços, estágio, busca e histórico. */
@SpringBootTest
@AutoConfigureMockMvc
class FichaDaEmpresaIT {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    private static final String SEDE = """
            {"tipo":"SEDE","cep":"01310-100","logradouro":"Avenida Paulista","numero":"1000","complemento":"cj 51",
             "bairro":"Bela Vista","municipio":"São Paulo","codigoIbge":"3550308","uf":"sp"}""";

    @Test
    void cadastraFichaCompletaComEnderecos() throws Exception {
        String cnpj = DocumentosDeTeste.cnpj();
        mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"documento":"%s","razaoSocial":"Ficha Completa Ltda","nomeFantasia":"Ficha",
                                 "inscricaoEstadual":"123.456.789.110","inscricaoMunicipal":"9876","segmento":"CLINICA",
                                 "porte":"EPP","qtdUsuarios":12,"origem":"CONTADOR_PARCEIRO","enderecos":[%s]}
                                """.formatted(cnpj, SEDE)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.porte").value("EPP"))
                .andExpect(jsonPath("$.origem").value("CONTADOR_PARCEIRO"))
                .andExpect(jsonPath("$.inscricaoEstadual").value("123.456.789.110"))
                .andExpect(jsonPath("$.enderecos", hasSize(1)))
                .andExpect(jsonPath("$.enderecos[0].cep").value("01310100"))
                .andExpect(jsonPath("$.enderecos[0].uf").value("SP"))
                .andExpect(jsonPath("$.enderecos[0].codigoIbge").value("3550308"));
    }

    @Test
    void substituiEnderecosSemDuplicarTipo() throws Exception {
        UUID id = criar("Endereços SA", "[" + SEDE + "]");
        String cobranca = SEDE.replace("SEDE", "COBRANCA").replace("1000", "200");

        // Atualiza a sede no lugar e acrescenta cobrança.
        mvc.perform(put("/api/v1/empresas/" + id).with(operador("PERFORMA_COMERCIAL"))
                        .header("If-Match", "\"0\"").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"razaoSocial":"Endereços SA","enderecos":[%s,%s]}
                                """.formatted(SEDE.replace("1000", "1001"), cobranca)))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""))
                .andExpect(jsonPath("$.enderecos[*].tipo", contains("SEDE", "COBRANCA")))
                .andExpect(jsonPath("$.enderecos[0].numero").value("1001"));

        // Sem endereços na lista, eles saem.
        mvc.perform(put("/api/v1/empresas/" + id).with(operador("PERFORMA_COMERCIAL"))
                        .header("If-Match", "\"1\"").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razaoSocial\":\"Endereços SA\",\"enderecos\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enderecos", hasSize(0)));

        // Dois do mesmo tipo é erro.
        mvc.perform(put("/api/v1/empresas/" + id).with(operador("PERFORMA_COMERCIAL"))
                        .header("If-Match", "\"2\"").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razaoSocial\":\"Endereços SA\",\"enderecos\":[" + SEDE + "," + SEDE + "]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void mudaEstagioPorAcaoExplicitaEGeraHistorico() throws Exception {
        UUID id = criar("Estágios Ltda", "[]");

        mvc.perform(post("/api/v1/empresas/" + id + "/acoes/mudar-estagio").with(operador("PERFORMA_COMERCIAL"))
                        .header("If-Match", "\"0\"").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estagio\":\"DIAGNOSTICO\",\"motivo\":\" Reunião marcada \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estagio").value("DIAGNOSTICO"))
                .andExpect(header().string("ETag", "\"1\""));

        mvc.perform(post("/api/v1/empresas/" + id + "/acoes/mudar-estagio").with(operador("PERFORMA_TECNICO"))
                        .header("If-Match", "\"1\"").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estagio\":\"ATIVO\"}"))
                .andExpect(status().isForbidden());

        aguardarHistorico(id, 2);
        mvc.perform(get("/api/v1/empresas/" + id + "/historico").with(operador("PERFORMA_TECNICO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].acao").value("ESTAGIO_ALTERADO"))
                .andExpect(jsonPath("$[0].detalhes.de").value("LEAD"))
                .andExpect(jsonPath("$[0].detalhes.para").value("DIAGNOSTICO"))
                .andExpect(jsonPath("$[0].detalhes.motivo").value("Reunião marcada"))
                .andExpect(jsonPath("$[0].atorTipo").value("OPERADOR"))
                .andExpect(jsonPath("$[1].acao").value("EMPRESA_CRIADA"));
    }

    @Test
    void buscaPorNomeOuDocumento() throws Exception {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String cnpj = DocumentosDeTeste.cnpj();
        UUID id = criar(cnpj, "Buscável " + sufixo, "[]");

        mvc.perform(get("/api/v1/empresas").param("busca", "buscável " + sufixo).with(operador("PERFORMA_COMERCIAL")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(id.toString())));
        mvc.perform(get("/api/v1/empresas").param("busca", cnpj.substring(0, 8)).with(operador("PERFORMA_COMERCIAL")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(id.toString())));
        mvc.perform(get("/api/v1/empresas").param("busca", "buscável " + sufixo).param("estagio", "ATIVO")
                        .with(operador("PERFORMA_COMERCIAL")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem(id.toString()))));
    }

    @Test
    void clienteCompletaOProprioCadastroSemMexerNaOrigem() throws Exception {
        UUID id = criar("Cliente Edita Ltda", "[]");
        mvc.perform(put("/api/v1/empresas/" + id).with(operador("PERFORMA_COMERCIAL"))
                        .header("If-Match", "\"0\"").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razaoSocial\":\"Cliente Edita Ltda\",\"origem\":\"INDICACAO\"}"))
                .andExpect(status().isOk());

        mvc.perform(put("/api/v1/minha-empresa").with(cliente(id, "CLIENTE_ADMIN"))
                        .header("If-Match", "\"1\"").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"razaoSocial":"Cliente Edita Ltda","inscricaoMunicipal":"555","origem":"SITE",
                                 "enderecos":[%s]}""".formatted(SEDE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inscricaoMunicipal").value("555"))
                .andExpect(jsonPath("$.origem").value(nullValue()))
                .andExpect(jsonPath("$.enderecos", hasSize(1)));

        // A origem continua a que o time definiu.
        mvc.perform(get("/api/v1/empresas/" + id).with(operador("PERFORMA_COMERCIAL")))
                .andExpect(jsonPath("$.origem").value("INDICACAO"));

        // Leitor do cliente não edita.
        mvc.perform(put("/api/v1/minha-empresa").with(cliente(id, "CLIENTE_LEITOR"))
                        .header("If-Match", "\"2\"").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razaoSocial\":\"Tentativa\"}"))
                .andExpect(status().isForbidden());

        aguardarHistorico(id, 3);
        mvc.perform(get("/api/v1/empresas/" + id + "/historico").with(operador("PERFORMA_COMERCIAL")))
                .andExpect(jsonPath("$[0].acao").value("EMPRESA_ATUALIZADA"))
                .andExpect(jsonPath("$[0].atorTipo").value("CLIENTE"))
                .andExpect(jsonPath("$[0].detalhes.campos", contains("inscricaoMunicipal", "enderecos")));

        // O cliente não tem acesso ao histórico do time.
        mvc.perform(get("/api/v1/empresas/" + id + "/historico").with(cliente(id, "CLIENTE_ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void enderecoDeOutraEmpresaNaoApareceParaOCliente() throws Exception {
        UUID a = criar("RLS Endereço A", "[" + SEDE + "]");
        UUID b = criar("RLS Endereço B", "[" + SEDE + "]");

        List<UUID> visiveis = new TenantContext(a, TipoTenant.CLIENTE, "teste").executar(() ->
                jdbc.sql("select empresa_id from clientes.endereco where empresa_id in (:a, :b)")
                        .param("a", a).param("b", b).query(UUID.class).list());
        assertThat(visiveis).containsExactly(a);
    }

    private UUID criar(String razaoSocial, String enderecos) throws Exception {
        return criar(DocumentosDeTeste.cnpj(), razaoSocial, enderecos);
    }

    private UUID criar(String cnpj, String razaoSocial, String enderecos) throws Exception {
        String body = mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"" + cnpj + "\",\"razaoSocial\":\"" + razaoSocial
                                + "\",\"enderecos\":" + enderecos + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private void aguardarHistorico(UUID empresa, int eventos) throws InterruptedException {
        Instant limite = Instant.now().plus(Duration.ofSeconds(10));
        while (Instant.now().isBefore(limite)) {
            Integer n = jdbc.sql("select count(*) from auditoria.evento_auditoria where tenant_id = :id")
                    .param("id", empresa).query(Integer.class).single();
            if (n >= eventos) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Histórico não chegou a " + eventos + " eventos");
    }
}
