package br.com.performacloud.platform.core.vendas.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.TENANT_PERFORMA;
import static br.com.performacloud.platform.core.TokensDeTeste.cliente;
import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static br.com.performacloud.platform.core.TokensDeTeste.token;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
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

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.DocumentosDeTeste;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;
import br.com.performacloud.platform.core.vendas.CapturaDeLeads;
import br.com.performacloud.platform.core.vendas.CapturaDeLeads.LeadCapturado;

/** Funil de vendas: do lead ao cliente, com tarefas, linha do tempo, captura automática e permissões. */
@SpringBootTest
@AutoConfigureMockMvc
class VendasIT {

    private static final String LEADS = "/api/v1/vendas/leads";
    private static final String TAREFAS = "/api/v1/vendas/tarefas";

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    CapturaDeLeads captura;

    private final String mariana = "u-" + UUID.randomUUID();

    private JwtRequestPostProcessor comoMariana() {
        return token(TENANT_PERFORMA, TipoTenant.OPERADOR, "PERFORMA_COMERCIAL", mariana);
    }

    @Test
    void leadAndaPeloFunilComTarefasEViraEmpresa() throws Exception {
        String campanha = "Campanha " + UUID.randomUUID().toString().substring(0, 8);
        String corpo = mvc.perform(post(LEADS).with(comoMariana()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Carla Moraes","empresa":"Silva & Moraes","canal":"LINKEDIN","campanha":"%s",
                                 "whatsapp":"(11) 99999-8888","valorEstimado":890}
                                """.formatted(campanha)))
                .andExpect(status().isCreated())
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(jsonPath("$.estagio").value("NOVO"))
                .andExpect(jsonPath("$.whatsapp").value("11999998888"))
                .andExpect(jsonPath("$.responsavel.id").value(mariana))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(corpo, "$.id");

        // Tarefa de follow-up atrasada aparece no cartão do funil e na lista "minhas tarefas".
        String venceu = Instant.now().minus(1, ChronoUnit.HOURS).toString();
        String tarefa = JsonPath.read(mvc.perform(post(LEADS + "/" + id + "/tarefas").with(comoMariana())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"WHATSAPP\",\"titulo\":\"Mandar apresentação\",\"venceEm\":\"" + venceu + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.responsavel.id").value(mariana))
                .andReturn().getResponse().getContentAsString(), "$.id");

        mvc.perform(get(LEADS).param("busca", campanha.toLowerCase()).with(comoMariana()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].tarefasAbertas").value(1))
                .andExpect(jsonPath("$[0].tarefasAtrasadas").value(1));
        mvc.perform(get(TAREFAS).param("responsavel", "eu").with(comoMariana()))
                .andExpect(jsonPath("$[*].id", Matchers.hasItem(tarefa)))
                .andExpect(jsonPath("$[0].lead.nome").value("Carla Moraes"));

        mvc.perform(post(TAREFAS + "/" + tarefa + "/acoes/concluir").with(comoMariana())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nota\":\"Pediu proposta\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.concluidaEm").exists());

        mvc.perform(post(LEADS + "/" + id + "/acoes/mover").with(comoMariana()).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estagio\":\"PROPOSTA\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""));
        mvc.perform(post(LEADS + "/" + id + "/acoes/mover").with(comoMariana()).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estagio\":\"NEGOCIACAO\"}"))
                .andExpect(status().isPreconditionFailed());
        mvc.perform(post(LEADS + "/" + id + "/acoes/mover").with(comoMariana()).header("If-Match", "\"1\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estagio\":\"PERDIDO\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post(LEADS + "/" + id + "/interacoes").with(comoMariana()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"LIGACAO\",\"descricao\":\"Conversou com o sócio\"}"))
                .andExpect(status().isCreated());

        // A conversão só aceita uma empresa que existe.
        mvc.perform(post(LEADS + "/" + id + "/acoes/converter").with(comoMariana()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empresaId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isUnprocessableContent());
        String empresa = JsonPath.read(mvc.perform(post("/api/v1/empresas").with(comoMariana())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"" + DocumentosDeTeste.cnpj() + "\",\"razaoSocial\":\"Silva & Moraes Advogados\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(post(LEADS + "/" + id + "/acoes/converter").with(comoMariana()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empresaId\":\"" + empresa + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estagio").value("GANHO"))
                .andExpect(jsonPath("$.empresaId").value(empresa));
        mvc.perform(post(LEADS + "/" + id + "/acoes/converter").with(comoMariana()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empresaId\":\"" + empresa + "\"}"))
                .andExpect(status().isConflict());

        mvc.perform(get(LEADS + "/" + id + "/interacoes").with(comoMariana()))
                .andExpect(jsonPath("$[*].tipo", Matchers.contains("CONVERSAO", "LIGACAO", "ESTAGIO", "WHATSAPP", "CRIACAO")))
                .andExpect(jsonPath("$[3].descricao").value("Mandar apresentação\nPediu proposta"))
                .andExpect(jsonPath("$[0].descricao").value("Virou cliente: Silva & Moraes Advogados"));
    }

    @Test
    void editaLeadTrocaResponsavelEPerdeComMotivo() throws Exception {
        String id = JsonPath.read(mvc.perform(post(LEADS).with(comoMariana()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Rafael\",\"canal\":\"FACEBOOK\"}"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(put(LEADS + "/" + id).with(comoMariana()).header("If-Match", "\"0\"").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Rafael Souza\",\"canal\":\"INSTAGRAM\",\"responsavelId\":\"u-pedro\",\"responsavelNome\":\"Pedro\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canal").value("INSTAGRAM"))
                .andExpect(jsonPath("$.responsavel.nome").value("Pedro"));
        mvc.perform(get(LEADS).param("responsavel", "eu").with(comoMariana()))
                .andExpect(jsonPath("$[*].id", Matchers.not(Matchers.hasItem(id))));
        mvc.perform(post(LEADS + "/" + id + "/acoes/mover").with(comoMariana()).header("If-Match", "\"1\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estagio\":\"PERDIDO\",\"motivo\":\"Sem orçamento\"}"))
                .andExpect(jsonPath("$.estagio").value("PERDIDO"))
                .andExpect(jsonPath("$.motivoPerda").value("Sem orçamento"));
        mvc.perform(get(LEADS + "/" + id + "/interacoes").with(comoMariana()))
                .andExpect(jsonPath("$[0].descricao").value("Moveu de Novo para Perdido. Motivo: Sem orçamento"))
                .andExpect(jsonPath("$[1].descricao").value("Responsável: Pedro"));
        mvc.perform(post(LEADS).with(comoMariana()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Sem canal\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Informe o canal de origem do lead"));
    }

    @Test
    void capturaAutomaticaNaoDuplica() {
        String externo = "leadgen-" + UUID.randomUUID();
        LeadCapturado lead = new LeadCapturado("FACEBOOK", externo, "Black Friday", "Ana", null, "ana@exemplo.com",
                "11988887777", "Quantos usuários? 10");
        TenantContext n8n = new TenantContext(TENANT_PERFORMA, TipoTenant.OPERADOR, "integracao-meta");
        UUID primeiro = n8n.executar(() -> captura.registrar(lead));
        UUID segundo = n8n.executar(() -> captura.registrar(lead));
        assertThat(segundo).isEqualTo(primeiro);
    }

    @Test
    void soOTimeComercialEAdminMexemNoFunil() throws Exception {
        mvc.perform(get(LEADS).with(operador("PERFORMA_ADMIN"))).andExpect(status().isOk());
        mvc.perform(get(LEADS).with(operador("PERFORMA_TECNICO"))).andExpect(status().isForbidden());
        mvc.perform(get(TAREFAS).with(operador("PERFORMA_FINANCEIRO"))).andExpect(status().isForbidden());
        mvc.perform(get(LEADS).with(cliente(UUID.randomUUID(), "CLIENTE_ADMIN"))).andExpect(status().isForbidden());
    }
}
