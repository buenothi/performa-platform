package br.com.performacloud.platform.core.contatos.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.cliente;
import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.DocumentosDeTeste;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/** Contatos pelas duas faces, com permissões, anonimização e Row Level Security. */
@SpringBootTest
@AutoConfigureMockMvc
class ContatosIT {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Test
    void timeCadastraEditaERemoveContato() throws Exception {
        UUID empresa = criarEmpresa();
        String cpf = DocumentosDeTeste.cpf();
        String base = "/api/v1/empresas/" + empresa + "/contatos";

        String body = mvc.perform(post(base).with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Carla Souza","cpf":"%s","email":"Carla@Exemplo.com.br",
                                 "whatsapp":"+55 (11) 98888-7777","cargo":"Sócia",
                                 "papeis":["SIGNATARIO","FOCAL"],"consentimentoComunicacao":true}
                                """.formatted(cpf)))
                .andExpect(status().isCreated())
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(jsonPath("$.email").value("carla@exemplo.com.br"))
                .andExpect(jsonPath("$.whatsapp").value("11988887777"))
                .andExpect(jsonPath("$.cpf").value(cpf))
                .andExpect(jsonPath("$.papeis", contains("FOCAL", "SIGNATARIO")))
                .andExpect(jsonPath("$.consentimentoComunicacaoEm").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");

        mvc.perform(put(base + "/" + id).with(operador("PERFORMA_COMERCIAL")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Carla Souza\",\"email\":\"carla@exemplo.com.br\",\"papeis\":[\"FINANCEIRO\"]}"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""))
                .andExpect(jsonPath("$.papeis", contains("FINANCEIRO")))
                .andExpect(jsonPath("$.consentimentoComunicacaoEm").isEmpty());

        // Versão velha: 412.
        mvc.perform(put(base + "/" + id).with(operador("PERFORMA_COMERCIAL")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Outra\",\"email\":\"x@y.com\"}"))
                .andExpect(status().isPreconditionFailed());

        mvc.perform(get(base).with(operador("PERFORMA_TECNICO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mvc.perform(delete(base + "/" + id).with(operador("PERFORMA_COMERCIAL")))
                .andExpect(status().isNoContent());
        mvc.perform(get(base).with(operador("PERFORMA_COMERCIAL")))
                .andExpect(jsonPath("$", hasSize(0)));

        // O registro fica, sem dado pessoal.
        Map<String, Object> linha = new TenantContext(empresa, TipoTenant.CLIENTE, "teste").executar(() ->
                jdbc.sql("select nome, cpf, email, whatsapp, excluido_em from contatos.contato where id = :id")
                        .param("id", UUID.fromString(id)).query().singleRow());
        assertThat(linha.get("nome")).isEqualTo("Contato removido");
        assertThat(linha.get("cpf")).isNull();
        assertThat(linha.get("email")).isNull();
        assertThat(linha.get("whatsapp")).isNull();
        assertThat(linha.get("excluido_em")).isNotNull();
    }

    @Test
    void validaDadosDoContato() throws Exception {
        String base = "/api/v1/empresas/" + criarEmpresa() + "/contatos";
        mvc.perform(post(base).with(operador("PERFORMA_COMERCIAL")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Sem meio de contato\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Informe pelo menos um meio de contato: e-mail, telefone ou WhatsApp"));
        mvc.perform(post(base).with(operador("PERFORMA_COMERCIAL")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"CPF ruim\",\"cpf\":\"111.111.111-11\",\"email\":\"a@b.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("CPF inválido"));
        mvc.perform(post(base).with(operador("PERFORMA_COMERCIAL")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Papel ruim\",\"email\":\"a@b.com\",\"papeis\":[\"CHEFE\"]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(base).with(operador("PERFORMA_TECNICO")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Sem permissão\",\"email\":\"a@b.com\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/empresas/" + UUID.randomUUID() + "/contatos").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Empresa inexistente\",\"email\":\"a@b.com\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void clienteCuidaDosProprioContatosESoDeles() throws Exception {
        UUID a = criarEmpresa();
        UUID b = criarEmpresa();
        String contatoB = criarContato(b, "Bruno de B");

        mvc.perform(post("/api/v1/minha-empresa/contatos").with(cliente(a, "CLIENTE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Ana de A\",\"telefone\":\"(11) 3333-4444\",\"papeis\":[\"FOCAL\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.empresaId").value(a.toString()))
                .andExpect(jsonPath("$.telefone").value("1133334444"));

        mvc.perform(get("/api/v1/minha-empresa/contatos").with(cliente(a, "CLIENTE_LEITOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nome", contains("Ana de A")));

        // O contato de B não existe para A, nem por id.
        mvc.perform(put("/api/v1/minha-empresa/contatos/" + contatoB).with(cliente(a, "CLIENTE_ADMIN"))
                        .header("If-Match", "\"0\"").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Invasão\",\"email\":\"x@y.com\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/minha-empresa/contatos/" + contatoB).with(cliente(a, "CLIENTE_ADMIN")))
                .andExpect(status().isNotFound());

        // Nem pela rota do time.
        mvc.perform(get("/api/v1/empresas/" + b + "/contatos").with(cliente(a, "CLIENTE_ADMIN")))
                .andExpect(status().isForbidden());

        // Leitor não escreve.
        mvc.perform(post("/api/v1/minha-empresa/contatos").with(cliente(a, "CLIENTE_LEITOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Leitor\",\"email\":\"l@a.com\"}"))
                .andExpect(status().isForbidden());

        // Row Level Security: no contexto de A, uma consulta sem filtro não vê os contatos de B.
        List<UUID> empresasVisiveis = new TenantContext(a, TipoTenant.CLIENTE, "teste").executar(() ->
                jdbc.sql("select distinct empresa_id from contatos.contato").query(UUID.class).list());
        assertThat(empresasVisiveis).containsExactly(a);
    }

    private UUID criarEmpresa() throws Exception {
        String body = mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"" + DocumentosDeTeste.cnpj() + "\",\"razaoSocial\":\"Contatos Ltda\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private String criarContato(UUID empresa, String nome) throws Exception {
        String body = mvc.perform(post("/api/v1/empresas/" + empresa + "/contatos").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"" + nome + "\",\"email\":\"b@b.com\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }
}
