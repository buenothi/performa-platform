package br.com.performacloud.platform.core.financeiro.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.cliente;
import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.DocumentosDeTeste;
import tools.jackson.databind.json.JsonMapper;

/**
 * Do contrato ativo ao livro: faturamento automático, recebimento, despesa paga, lançamento manual, estorno,
 * inadimplência e os relatórios fechando (débitos = créditos, ativo = passivo + PL).
 */
@SpringBootTest
@AutoConfigureMockMvc
class FinanceiroIT {

    private static final String F = "/api/v1/financeiro";
    private static final String SEDE = """
            {"tipo":"SEDE","cep":"01310-100","logradouro":"Avenida Paulista","numero":"1000",
             "bairro":"Bela Vista","municipio":"São Paulo","uf":"SP"}""";
    private static final String CORPO = "<p>Contrato {{contrato.numero}} de {{empresa.razao_social}}</p>";

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    private final RequestPostProcessor financeiro = operador("PERFORMA_FINANCEIRO");

    @Test
    void doContratoAtivoAoBalancoFechado() throws Exception {
        UUID empresa = criarEmpresa();
        String numero = contratoAtivo(empresa);

        // Rotina diária: a implantação e a mensalidade do mês nascem com a receita reconhecida.
        mvc.perform(post(F + "/faturamento/acoes/executar").with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bancoConfigurado").value(false));
        String lista = mvc.perform(get(F + "/cobrancas").param("empresaId", empresa.toString()).with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].tipo", hasItem("IMPLANTACAO")))
                .andExpect(jsonPath("$[*].tipo", hasItem("MENSALIDADE")))
                .andExpect(jsonPath("$[0].contratoNumero").value(numero))
                .andExpect(jsonPath("$[0].gateway").value("MANUAL"))
                .andReturn().getResponse().getContentAsString();
        String mensalidade = idDoTipo(lista, "MENSALIDADE");
        String implantacao = idDoTipo(lista, "IMPLANTACAO");
        // Rodar de novo não duplica.
        mvc.perform(post(F + "/faturamento/acoes/executar").with(financeiro)).andExpect(status().isOk());
        List<Object> mensalidades = JsonPath.read(mvc.perform(get(F + "/cobrancas")
                        .param("empresaId", empresa.toString()).with(financeiro)).andReturn().getResponse()
                .getContentAsString(), "$[?(@.tipo == 'MENSALIDADE' && @.competencia == '" + hoje().withDayOfMonth(1)
                + "')]");
        assertThat(mensalidades).hasSize(1);

        // Recebeu com juros: o excedente vai para receita financeira.
        mvc.perform(com(post(F + "/cobrancas/" + mensalidade + "/acoes/receber"), financeiro,
                        Map.of("data", hoje().toString(), "valorRecebido", 1262.50)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEBIDA"))
                .andExpect(jsonPath("$.valorRecebido").value(1262.50));
        mvc.perform(com(post(F + "/cobrancas/" + mensalidade + "/acoes/receber"), financeiro, Map.of()))
                .andExpect(status().isConflict());

        // Implantação cancelada: a receita é estornada.
        mvc.perform(com(post(F + "/cobrancas/" + implantacao + "/acoes/cancelar"), financeiro,
                        Map.of("motivo", "Implantação dispensada na negociação")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADA"));

        Map<String, String> contas = contasPorCodigo();

        // Despesa já paga: nuvem, R$ 300.
        mvc.perform(com(post(F + "/despesas"), financeiro, Map.of("descricao", "Servidores de dezembro",
                        "fornecedor", "Hostinger", "contaId", contas.get("4.1.1.01"), "vencimento", hoje().toString(),
                        "valor", 300, "pagaEm", hoje().toString())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAGA"))
                .andExpect(jsonPath("$.contaCodigo").value("4.1.1.01"));
        // Despesa em conta de disponibilidade é recusada.
        mvc.perform(com(post(F + "/despesas"), financeiro, Map.of("descricao", "x", "contaId", contas.get("1.1.1.01"),
                        "vencimento", hoje().toString(), "valor", 1)))
                .andExpect(status().isUnprocessableContent());

        // Lançamento manual: integralização de capital.
        String capital = id(mvc.perform(com(post(F + "/lancamentos"), financeiro, lancamento("Integralização de capital",
                        contas.get("1.1.1.02"), contas.get("2.3.1.01"), 10000)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.origem").value("MANUAL"))
                .andExpect(jsonPath("$.partidas[0].contaCodigo").value("1.1.1.02"))
                .andReturn().getResponse().getContentAsString());
        // Desbalanceado e em conta sintética: recusados.
        Map<String, Object> torto = lancamento("Torto", contas.get("1.1.1.02"), contas.get("2.3.1.01"), 10);
        ((List<Map<String, Object>>) torto.get("partidas")).get(1).put("valor", 9);
        mvc.perform(com(post(F + "/lancamentos"), financeiro, torto)).andExpect(status().isUnprocessableContent());
        mvc.perform(com(post(F + "/lancamentos"), financeiro, lancamento("Sintética", contas.get("1.1.1"),
                        contas.get("2.3.1.01"), 10)))
                .andExpect(status().isUnprocessableContent());

        // Estorno: uma vez só, e só de lançamento manual.
        mvc.perform(com(post(F + "/lancamentos/" + capital + "/acoes/estornar"), financeiro,
                        Map.of("motivo", "Valor errado")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.origem").value("ESTORNO"))
                .andExpect(jsonPath("$.partidas[0].lado").value("C"));
        mvc.perform(com(post(F + "/lancamentos/" + capital + "/acoes/estornar"), financeiro, Map.of("motivo", "De novo")))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(com(post(F + "/lancamentos"), financeiro, lancamento("Integralização de capital",
                        contas.get("1.1.1.02"), contas.get("2.3.1.01"), 5000)))
                .andExpect(status().isCreated());

        // Relatórios fecham.
        mvc.perform(get(F + "/relatorios/balancete").with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fechado").value(true));
        mvc.perform(get(F + "/relatorios/balanco").with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fechado").value(true));
        String dre = mvc.perform(get(F + "/relatorios/dre").with(financeiro))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(numero(dre, "$.secoes[?(@.classe == 'RECEITA_FINANCEIRA')].total")).isGreaterThanOrEqualTo(12.5);
        assertThat(numero(dre, "$.secoes[?(@.classe == 'CUSTO')].total")).isLessThanOrEqualTo(-300);
        String caixa = mvc.perform(get(F + "/relatorios/livro-caixa").with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.natureza").value("DEVEDORA"))
                .andReturn().getResponse().getContentAsString();
        List<String> historicos = JsonPath.read(caixa, "$.linhas[*].historico");
        assertThat(historicos).anyMatch(h -> h.startsWith("Recebimento: Mensalidade") && h.endsWith(numero));
        assertThat(historicos).contains("Pagamento: Servidores de dezembro - Hostinger");
        double inicial = numero(caixa, "$.saldoInicial");
        double entradas = numero(caixa, "$.totalEntradas");
        double saidas = numero(caixa, "$.totalSaidas");
        assertThat(numero(caixa, "$.saldoFinal")).isEqualTo(inicial + entradas - saidas, org.assertj.core.data.Offset.offset(0.001));
        String fluxo = mvc.perform(get(F + "/relatorios/fluxo-de-caixa").with(financeiro))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(numero(fluxo, "$.saldoFinal")).isEqualTo(numero(caixa, "$.saldoFinal"),
                org.assertj.core.data.Offset.offset(0.001));
        assertThat(numero(fluxo, "$.atividades[?(@.atividade == 'FINANCIAMENTO')].liquido")).isGreaterThanOrEqualTo(5000);
        mvc.perform(get(F + "/relatorios/razao").param("contaId", contas.get("2.3.1.01")).with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.natureza").value("CREDORA"));

        // Inadimplência: uma avulsa vencida há 5 dias.
        mvc.perform(com(post(F + "/cobrancas"), financeiro, Map.of("empresaId", empresa.toString(),
                        "descricao", "Visita técnica", "valor", 150, "vencimento", hoje().minusDays(5).toString())))
                .andExpect(status().isCreated());
        mvc.perform(post(F + "/faturamento/acoes/executar").with(financeiro))
                .andExpect(jsonPath("$.vencidas").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        String adimplencia = mvc.perform(get(F + "/adimplencia").with(financeiro)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> minha = JsonPath.read(adimplencia, "$[?(@.empresaId == '" + empresa + "')]");
        assertThat(minha).hasSize(1);
        assertThat(minha.getFirst().get("inadimplente")).isEqualTo(true);
        assertThat(((Number) minha.getFirst().get("maiorAtrasoDias")).intValue()).isEqualTo(5);
        mvc.perform(get(F + "/resumo").with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientesInadimplentes").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }

    @Test
    void planoDeContasLivreComRegras() throws Exception {
        RequestPostProcessor admin = operador("PERFORMA_ADMIN");
        Map<String, String> contas = contasPorCodigo();
        String codigo = "1.1.1." + (50 + (int) (Math.random() * 900));
        Map<String, Object> nova = new LinkedHashMap<>();
        nova.put("contaPaiId", contas.get("1.1.1"));
        nova.put("codigo", codigo);
        nova.put("tipo", "ANALITICA");
        nova.put("nome", "Banco Inter");
        String criada = mvc.perform(com(post(F + "/contas"), admin, nova))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.grupo").value("ATIVO"))
                .andExpect(jsonPath("$.natureza").value("DEVEDORA"))
                .andExpect(jsonPath("$.disponibilidade").value(true))
                .andExpect(jsonPath("$.nivel").value(4))
                .andReturn().getResponse().getContentAsString();
        String id = id(criada);
        mvc.perform(com(post(F + "/contas"), admin, nova)).andExpect(status().isUnprocessableContent());
        nova.put("codigo", "2.1.9");
        mvc.perform(com(post(F + "/contas"), admin, nova)).andExpect(status().isBadRequest());
        nova.put("contaPaiId", contas.get("1.1.1.01"));
        nova.put("codigo", "1.1.1.01.1");
        mvc.perform(com(post(F + "/contas"), admin, nova)).andExpect(status().isUnprocessableContent());

        // Receita nova com linha da DRE herdada da mãe.
        Map<String, Object> receita = new LinkedHashMap<>(Map.of("contaPaiId", contas.get("3.1.1"),
                "codigo", "3.1.1." + (50 + (int) (Math.random() * 900)), "tipo", "ANALITICA", "nome", "Consultoria"));
        mvc.perform(com(post(F + "/contas"), admin, receita))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classeDreEfetiva").value("RECEITA_BRUTA"));

        // Renomear exige a versão; conta com papel não se desativa; conta livre se exclui.
        Map<String, Object> edicao = new LinkedHashMap<>(Map.of("nome", "Banco Inter PJ", "ativa", true));
        mvc.perform(com(put(F + "/contas/" + id).header("If-Match", "\"0\""), admin, edicao))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Banco Inter PJ"));
        mvc.perform(com(put(F + "/contas/" + id).header("If-Match", "\"0\""), admin, edicao))
                .andExpect(status().isPreconditionFailed());
        mvc.perform(com(put(F + "/contas/" + contas.get("1.1.2.01")).header("If-Match", "\"0\""), admin,
                        Map.of("nome", "Clientes a receber", "ativa", false)))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(delete(F + "/contas/" + id).with(admin)).andExpect(status().isNoContent());
        mvc.perform(delete(F + "/contas/" + contas.get("1.1")).with(admin)).andExpect(status().isUnprocessableContent());

        // Quem não é do financeiro (comercial, técnico, cliente) não entra.
        mvc.perform(get(F + "/contas").with(operador("PERFORMA_COMERCIAL"))).andExpect(status().isForbidden());
        mvc.perform(get(F + "/resumo").with(cliente(UUID.randomUUID(), "CLIENTE_ADMIN")))
                .andExpect(status().isForbidden());
        mvc.perform(get(F + "/lancamentos").with(operador("PERFORMA_TECNICO"))).andExpect(status().isForbidden());

        // Regras do faturamento: o administrador muda com a versão; multa acima de 2% é recusada.
        String cfg = mvc.perform(get(F + "/configuracao").with(admin)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String etag = String.valueOf(((Number) JsonPath.read(cfg, "$.versao")).longValue());
        Map<String, Object> regras = new LinkedHashMap<>(Map.of("diaVencimento", 10, "antecedenciaDias", 10,
                "forma", "BOLETO", "multaPercentual", 2, "jurosMensal", 1,
                "faturarDesde", hoje().withDayOfMonth(1).toString(), "envioAutomatico", true));
        regras.put("multaPercentual", 5);
        mvc.perform(com(put(F + "/configuracao").header("If-Match", "\"" + etag + "\""), admin, regras))
                .andExpect(status().isBadRequest());
        regras.put("multaPercentual", 2);
        mvc.perform(com(put(F + "/configuracao").header("If-Match", "\"" + etag + "\""), admin, regras))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.forma").value("BOLETO"));

        // Webhook do Asaas sem token configurado: recusado.
        mvc.perform(post("/api/v1/publico/financeiro/asaas").header("asaas-access-token", "qualquer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"PAYMENT_RECEIVED\",\"payment\":{\"id\":\"pay_1\",\"status\":\"RECEIVED\"}}"))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- apoio

    private String contratoAtivo(UUID empresa) throws Exception {
        String modelo = id(mvc.perform(com(post("/api/v1/modelos"), operador("PERFORMA_JURIDICO"),
                        Map.of("nome", "Financeiro " + UUID.randomUUID(), "corpo", CORPO)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/v1/modelos/" + modelo + "/acoes/publicar").with(operador("PERFORMA_ADMIN"))
                .header("If-Match", "\"0\"")).andExpect(status().isOk());
        mvc.perform(com(post("/api/v1/empresas/" + empresa + "/contatos"), operador("PERFORMA_COMERCIAL"),
                        Map.of("nome", "Rita Lima", "email", "rita@exemplo.com.br",
                                "papeis", List.of("SIGNATARIO", "FOCAL", "FINANCEIRO"))))
                .andExpect(status().isCreated());
        String base = "/api/v1/empresas/" + empresa + "/contratos";
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("modeloId", modelo);
        c.put("vigenciaInicio", hoje().toString());
        c.put("itens", List.of(Map.of("descricao", "Plano Essencial", "quantidade", 10, "valorUnitario", 125,
                "valorImplantacao", 800)));
        c.put("variaveisManuais", Map.of());
        String criado = mvc.perform(com(post(base), operador("PERFORMA_COMERCIAL"), c))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = id(criado);
        String enviado = mvc.perform(post(base + "/" + id + "/acoes/enviar-assinatura")
                        .with(operador("PERFORMA_COMERCIAL")).header("If-Match", "\"0\""))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String hash = JsonPath.read(enviado, "$.documento.hashSha256");
        mvc.perform(com(post("/api/v1/minha-empresa/contratos/" + id + "/acoes/aceitar"),
                        cliente(empresa, "CLIENTE_ADMIN"), Map.of("hashSha256", hash, "concordo", true)))
                .andExpect(jsonPath("$.status").value("ATIVO"));
        return JsonPath.read(criado, "$.numero");
    }

    private UUID criarEmpresa() throws Exception {
        String body = mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"" + DocumentosDeTeste.cnpj()
                                + "\",\"razaoSocial\":\"Financeiro Teste Ltda\",\"enderecos\":[" + SEDE + "]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private Map<String, String> contasPorCodigo() throws Exception {
        String body = mvc.perform(get(F + "/contas").with(financeiro)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> lista = JsonPath.read(body, "$");
        Map<String, String> porCodigo = new LinkedHashMap<>();
        lista.forEach(c -> porCodigo.put((String) c.get("codigo"), (String) c.get("id")));
        return porCodigo;
    }

    private static Map<String, Object> lancamento(String historico, String debito, String credito, double valor) {
        Map<String, Object> l = new LinkedHashMap<>();
        l.put("data", hoje().toString());
        l.put("historico", historico);
        l.put("partidas", new java.util.ArrayList<>(List.of(
                new LinkedHashMap<>(Map.of("contaId", debito, "lado", "D", "valor", valor)),
                new LinkedHashMap<>(Map.of("contaId", credito, "lado", "C", "valor", valor)))));
        return l;
    }

    private static String idDoTipo(String lista, String tipo) {
        List<String> ids = JsonPath.read(lista, "$[?(@.tipo == '" + tipo + "')].id");
        assertThat(ids).isNotEmpty();
        return ids.getFirst();
    }

    private static double numero(String json, String caminho) {
        Object v = JsonPath.read(json, caminho);
        if (v instanceof List<?> l) {
            v = l.getFirst();
        }
        return new BigDecimal(v.toString()).doubleValue();
    }

    private MockHttpServletRequestBuilder com(MockHttpServletRequestBuilder req, RequestPostProcessor token,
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
