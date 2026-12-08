package br.com.performacloud.platform.core.contratos.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.cliente;
import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.DocumentosDeTeste;
import br.com.performacloud.platform.core.contratos.internal.aplicacao.ContratoService;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;
import tools.jackson.databind.json.JsonMapper;

/** Do modelo ao contrato ativo, pelas duas faces, com permissões e Row Level Security. */
@SpringBootTest
@AutoConfigureMockMvc
class ContratosIT {

    private static final String SEDE = """
            {"tipo":"SEDE","cep":"01310-100","logradouro":"Avenida Paulista","numero":"1000",
             "bairro":"Bela Vista","municipio":"São Paulo","uf":"SP"}""";

    private static final String CORPO = """
            <h1>Contrato {{contrato.numero}}</h1>
            <p>{{empresa.razao_social}}, {{documento empresa.documento}}, sede em {{empresa.endereco.completo}},
               representada por {{signatario.nome}}.</p>
            <table>{{#each itens}}<tr><td>{{descricao}}</td><td>{{moeda valor_mensal}}</td></tr>{{/each}}</table>
            <p>Total mensal {{moeda contrato.valor_mensal_total}} ({{extenso contrato.valor_mensal_total}}).</p>
            <p>Implantação em {{manual.prazo_implantacao}}.</p>
            """;

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    ContratoService contratos;

    @Test
    void doModeloAoContratoAtivo() throws Exception {
        String modelo = publicarModelo();
        UUID empresa = criarEmpresa();
        String base = "/api/v1/empresas/" + empresa + "/contratos";

        String criado = mvc.perform(com(post(base), operador("PERFORMA_COMERCIAL"),
                        contrato(modelo, hoje(), Map.of())))
                .andExpect(status().isCreated())
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(jsonPath("$.status").value("RASCUNHO"))
                .andExpect(jsonPath("$.numero", matchesPattern("PC-\\d{4}-\\d{4}")))
                .andExpect(jsonPath("$.valorMensalTotal").value(1250.00))
                .andExpect(jsonPath("$.modelo.versao").value(1))
                .andExpect(jsonPath("$.modelo.variaveisManuais[0]").value("prazo_implantacao"))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(criado, "$.id");
        String url = base + "/" + id;

        // Sem signatário, sem ponto focal e sem o campo manual: lista o que falta e não deixa enviar.
        mvc.perform(get(url + "/pre-visualizacao").with(operador("PERFORMA_COMERCIAL")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendencias", hasItem("Cadastre um contato com papel Signatário")))
                .andExpect(jsonPath("$.pendencias", hasItem("Cadastre um contato com papel Ponto focal")))
                .andExpect(jsonPath("$.pendencias", hasItem("Preencha o campo \"prazo_implantacao\" exigido pelo modelo")));
        mvc.perform(post(url + "/acoes/enviar-assinatura").with(operador("PERFORMA_COMERCIAL")).header("If-Match", "\"0\""))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.pendencias", hasItem("Cadastre um contato com papel Signatário")));

        criarSignatario(empresa);
        mvc.perform(com(put(url).header("If-Match", "\"0\""), operador("PERFORMA_COMERCIAL"),
                        contrato(modelo, hoje(), Map.of("prazo_implantacao", "15 dias úteis"))))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""));
        mvc.perform(get(url + "/pre-visualizacao").with(operador("PERFORMA_COMERCIAL")))
                .andExpect(jsonPath("$.pendencias", empty()))
                .andExpect(jsonPath("$.html", containsString("Contratos Teste Ltda")))
                .andExpect(jsonPath("$.html", containsString("Carla Souza")))
                .andExpect(jsonPath("$.html", containsString("R$ 1.250,00 (mil duzentos e cinquenta reais)")))
                .andExpect(jsonPath("$.html", containsString("15 dias úteis")));

        // Rascunho não existe para o cliente.
        mvc.perform(get("/api/v1/minha-empresa/contratos").with(cliente(empresa, "CLIENTE_ADMIN")))
                .andExpect(jsonPath("$", hasSize(0)));

        String enviado = mvc.perform(post(url + "/acoes/enviar-assinatura").with(operador("PERFORMA_COMERCIAL"))
                        .header("If-Match", "\"1\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_ASSINATURA"))
                .andExpect(jsonPath("$.documento.provedorAssinatura").value("ACEITE_SIMPLES"))
                .andReturn().getResponse().getContentAsString();
        String hash = JsonPath.read(enviado, "$.documento.hashSha256");

        // Cliente vê, baixa o PDF; outra empresa não enxerga.
        String meu = "/api/v1/minha-empresa/contratos/" + id;
        mvc.perform(get("/api/v1/minha-empresa/contratos").with(cliente(empresa, "CLIENTE_LEITOR")))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("AGUARDANDO_ASSINATURA"));
        mvc.perform(get(meu).with(cliente(empresa, "CLIENTE_LEITOR")))
                .andExpect(jsonPath("$.modelo").doesNotExist())
                .andExpect(jsonPath("$.documento.hashSha256").value(hash));
        byte[] pdf = mvc.perform(get(meu + "/documento.pdf").with(cliente(empresa, "CLIENTE_LEITOR")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        mvc.perform(get(meu).with(cliente(criarEmpresa(), "CLIENTE_ADMIN"))).andExpect(status().isNotFound());

        // Leitor não aceita; aceite de outro documento é recusado; o certo ativa (vigência começa hoje).
        mvc.perform(com(post(meu + "/acoes/aceitar"), cliente(empresa, "CLIENTE_LEITOR"),
                        Map.of("hashSha256", hash, "concordo", true)))
                .andExpect(status().isForbidden());
        mvc.perform(com(post(meu + "/acoes/aceitar"), cliente(empresa, "CLIENTE_ADMIN"),
                        Map.of("hashSha256", "0".repeat(64), "concordo", true)))
                .andExpect(status().isConflict());
        mvc.perform(com(post(meu + "/acoes/aceitar").header("X-Forwarded-For", "203.0.113.7, 10.0.0.2"),
                        cliente(empresa, "CLIENTE_ADMIN"), Map.of("hashSha256", hash, "concordo", true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ATIVO"))
                .andExpect(jsonPath("$.documento.aceite.ip").value("203.0.113.7"))
                .andExpect(jsonPath("$.historico[*].para", org.hamcrest.Matchers.contains("RASCUNHO",
                        "AGUARDANDO_ASSINATURA", "ASSINADO", "ATIVO")));

        mvc.perform(get("/api/v1/empresas/" + empresa).with(operador("PERFORMA_COMERCIAL")))
                .andExpect(jsonPath("$.estagio").value("ATIVO"));
        mvc.perform(get("/api/v1/contratos?status=ATIVO").with(operador("PERFORMA_FINANCEIRO")))
                .andExpect(jsonPath("$[?(@.id == '" + id + "')].empresa", hasItem("Contratos Teste Ltda")));
        assertThat(auditoria(id)).contains("CONTRATO_CRIADO", "CONTRATO_AGUARDANDO_ASSINATURA", "CONTRATO_ASSINADO",
                "CONTRATO_ATIVO");
    }

    @Test
    void reabrirCancelarEAtivacaoPeloJob() throws Exception {
        String modelo = publicarModelo();
        UUID empresa = criarEmpresa();
        criarSignatario(empresa);
        String base = "/api/v1/empresas/" + empresa + "/contratos";
        Map<String, String> manual = Map.of("prazo_implantacao", "10 dias");

        // Reabrir volta para rascunho e descarta o documento; cancelado depois do envio continua visível ao cliente.
        String a = id(mvc.perform(com(post(base), operador("PERFORMA_COMERCIAL"), contrato(modelo, hoje(), manual)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(post(base + "/" + a + "/acoes/enviar-assinatura").with(operador("PERFORMA_COMERCIAL"))
                .header("If-Match", "\"0\"")).andExpect(status().isOk());
        // O cliente pede ajustes: volta para rascunho (não cancela) e o time reenvia.
        mvc.perform(com(post("/api/v1/minha-empresa/contratos/" + a + "/acoes/recusar"),
                        cliente(empresa, "CLIENTE_ADMIN"), Map.of("motivo", "Faltou o módulo de backup")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RASCUNHO"));
        mvc.perform(post(base + "/" + a + "/acoes/enviar-assinatura").with(operador("PERFORMA_COMERCIAL"))
                .header("If-Match", "\"2\"")).andExpect(status().isOk());
        mvc.perform(com(post(base + "/" + a + "/acoes/reabrir").header("If-Match", "\"3\""),
                        operador("PERFORMA_COMERCIAL"), Map.of("motivo", "Cliente pediu mais usuários")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RASCUNHO"))
                .andExpect(jsonPath("$.documento").doesNotExist());
        mvc.perform(com(post(base + "/" + a + "/acoes/cancelar").header("If-Match", "\"4\""),
                        operador("PERFORMA_COMERCIAL"), Map.of("motivo", "Desistiu")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADO"));
        mvc.perform(get("/api/v1/minha-empresa/contratos/" + a).with(cliente(empresa, "CLIENTE_LEITOR")))
                .andExpect(jsonPath("$.status").value("CANCELADO"));

        // Vigência futura: assinado espera o dia; o job ativa quando chega.
        String b = id(mvc.perform(com(post(base), operador("PERFORMA_COMERCIAL"),
                        contrato(modelo, hoje().plusDays(10), manual)))
                .andReturn().getResponse().getContentAsString());
        String enviado = mvc.perform(post(base + "/" + b + "/acoes/enviar-assinatura")
                        .with(operador("PERFORMA_COMERCIAL")).header("If-Match", "\"0\""))
                .andReturn().getResponse().getContentAsString();
        String hash = JsonPath.read(enviado, "$.documento.hashSha256");
        mvc.perform(com(post("/api/v1/minha-empresa/contratos/" + b + "/acoes/aceitar"),
                        cliente(empresa, "CLIENTE_ADMIN"), Map.of("hashSha256", hash, "concordo", true)))
                .andExpect(jsonPath("$.status").value("ASSINADO"));
        TenantContext sistema = new TenantContext(UUID.randomUUID(), TipoTenant.OPERADOR, "teste");
        sistema.executar(() -> jdbc.sql("update contratos.contrato set vigencia_inicio = :d where id = :id")
                .param("d", java.sql.Date.valueOf(hoje())).param("id", UUID.fromString(b)).update());
        assertThat(sistema.executar(contratos::ativarOsQueComecaramHoje)).isGreaterThanOrEqualTo(1);
        mvc.perform(get(base + "/" + b).with(operador("PERFORMA_TECNICO")))
                .andExpect(jsonPath("$.status").value("ATIVO"))
                .andExpect(jsonPath("$.historico[3].atorTipo").value("SISTEMA"));
    }

    @Test
    void modeloSoPublicaComVariaveisConhecidasEPermissoesValem() throws Exception {
        String criado = mvc.perform(com(post("/api/v1/modelos"), operador("PERFORMA_JURIDICO"),
                        Map.of("nome", "Com erro", "corpo", "<p>{{empresa.cnpj}}</p>")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(criado, "$.id");
        mvc.perform(post("/api/v1/modelos/" + id + "/acoes/publicar").with(operador("PERFORMA_JURIDICO"))
                        .header("If-Match", "\"0\""))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.pendencias[0]").value("Variável desconhecida: {{empresa.cnpj}}"));
        mvc.perform(com(post("/api/v1/modelos"), operador("PERFORMA_JURIDICO"),
                        Map.of("nome", "Quebrado", "corpo", "{{#if x}}sem fim")))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(com(post("/api/v1/modelos/pre-visualizacao"), operador("PERFORMA_COMERCIAL"),
                        Map.of("corpo", "<p>{{empresa.razao_social}} {{manual.obs}}</p><script>x</script>")))
                .andExpect(jsonPath("$.pendencias", empty()))
                .andExpect(jsonPath("$.html", containsString("Clínica Exemplo Ltda [obs]")))
                .andExpect(jsonPath("$.html", org.hamcrest.Matchers.not(containsString("<script"))));

        mvc.perform(com(post("/api/v1/modelos"), operador("PERFORMA_COMERCIAL"), Map.of("nome", "x", "corpo", "y")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/modelos").with(cliente(UUID.randomUUID(), "CLIENTE_ADMIN")))
                .andExpect(status().isForbidden());
        mvc.perform(com(post("/api/v1/empresas/" + UUID.randomUUID() + "/contratos"), operador("PERFORMA_TECNICO"),
                        Map.of("modeloId", id)))
                .andExpect(status().isForbidden());
    }

    private String publicarModelo() throws Exception {
        String criado = mvc.perform(com(post("/api/v1/modelos"), operador("PERFORMA_JURIDICO"),
                        Map.of("nome", "Contrato padrão " + UUID.randomUUID(), "corpo", CORPO)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(criado, "$.id");
        mvc.perform(post("/api/v1/modelos/" + id + "/acoes/publicar").with(operador("PERFORMA_ADMIN"))
                        .header("If-Match", "\"0\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versoes", hasSize(1)))
                .andExpect(jsonPath("$.temRascunho").value(false));
        return id;
    }

    private Map<String, Object> contrato(String modelo, LocalDate inicio, Map<String, String> manuais) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("modeloId", modelo);
        c.put("vigenciaInicio", inicio.toString());
        c.put("itens", List.of(Map.of("descricao", "Plano Essencial (por usuário)", "quantidade", 10,
                "valorUnitario", 125, "valorImplantacao", 800)));
        c.put("variaveisManuais", manuais);
        return c;
    }

    private UUID criarEmpresa() throws Exception {
        String body = mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"" + DocumentosDeTeste.cnpj()
                                + "\",\"razaoSocial\":\"Contratos Teste Ltda\",\"enderecos\":[" + SEDE + "]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private void criarSignatario(UUID empresa) throws Exception {
        mvc.perform(com(post("/api/v1/empresas/" + empresa + "/contatos"), operador("PERFORMA_COMERCIAL"),
                        Map.of("nome", "Carla Souza", "email", "carla@exemplo.com.br",
                                "papeis", List.of("SIGNATARIO", "FOCAL"))))
                .andExpect(status().isCreated());
    }

    private List<String> auditoria(String contratoId) throws InterruptedException {
        List<String> acoes = List.of();
        for (int i = 0; i < 50 && acoes.size() < 4; i++) {
            acoes = jdbc.sql("select acao from auditoria.evento_auditoria where recurso_id = :id order by em")
                    .param("id", UUID.fromString(contratoId)).query(String.class).list();
            Thread.sleep(100);
        }
        return acoes;
    }

    private MockHttpServletRequestBuilder com(MockHttpServletRequestBuilder req,
                                              org.springframework.test.web.servlet.request.RequestPostProcessor token,
                                              Object corpo) {
        return req.with(token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corpo));
    }

    private static String id(String body) {
        return JsonPath.read(body, "$.id");
    }

    private static LocalDate hoje() {
        return LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    }
}
