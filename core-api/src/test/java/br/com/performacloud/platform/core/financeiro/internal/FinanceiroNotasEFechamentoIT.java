package br.com.performacloud.platform.core.financeiro.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.cliente;
import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.DocumentosDeTeste;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.EmissorDeNotas;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.GatewayDeCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Cobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoFinanceira;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoNfse;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Gateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal.SituacaoDaNota;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaNota;
import tools.jackson.databind.json.JsonMapper;

/**
 * NFS-e (com banco e emissor simulados no lugar do Asaas), faturas no Smart Cloud, baixa parcial, perda, desfazer
 * recebimento e pagamento, e o encerramento do exercício.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(FinanceiroNotasEFechamentoIT.Simulados.class)
class FinanceiroNotasEFechamentoIT {

    private static final String F = "/api/v1/financeiro";
    private static final String TOKEN = "segredo-do-webhook";

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    EmissorSimulado banco;

    private final RequestPostProcessor financeiro = operador("PERFORMA_FINANCEIRO");
    private final RequestPostProcessor admin = operador("PERFORMA_ADMIN");

    @Test
    void notaFiscalDoRecebimentoAoCancelamento() throws Exception {
        configurarNfse(true);
        UUID empresa = criarEmpresa();

        // Cobrança no banco; o pagamento chega pelo webhook e a nota sai na hora (regra: no recebimento).
        String cobranca = id(mvc.perform(com(post(F + "/cobrancas"), financeiro, Map.of("empresaId", empresa.toString(),
                        "descricao", "Consultoria de dezembro", "valor", 500, "vencimento", hoje().toString(),
                        "competencia", hoje().withDayOfMonth(1).toString(), "enviarAoBanco", true)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.gateway").value("ASAAS"))
                .andExpect(jsonPath("$.nota").doesNotExist())
                .andReturn().getResponse().getContentAsString());
        String pagamento = "pay_" + cobranca;
        webhook(Map.of("event", "PAYMENT_RECEIVED", "payment", Map.of("id", pagamento, "status", "RECEIVED",
                "value", 500, "netValue", 498.01, "paymentDate", hoje().toString())));
        String recebida = mvc.perform(get(F + "/cobrancas/" + cobranca).with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEBIDA"))
                .andExpect(jsonPath("$.nota.status").value("AGENDADA"))
                .andReturn().getResponse().getContentAsString();
        String nota = JsonPath.read(recebida, "$.nota.id");
        assertThat(banco.pedidos).containsKey(nota);
        assertThat(banco.pedidos.get(nota).cobrancaIdExterno()).isEqualTo(pagamento);
        assertThat(banco.pedidos.get(nota).descricao()).startsWith("Consultoria de dezembro - competência ");

        // A prefeitura autoriza: número, PDF e a provisão dos tributos no livro.
        webhook(Map.of("event", "INVOICE_AUTHORIZED", "invoice", Map.of("id", "inv_" + nota, "status", "AUTHORIZED",
                "number", "4321", "validationCode", "AB-12", "pdfUrl", "https://exemplo/nota.pdf",
                "effectiveDate", hoje().toString())));
        String autorizada = mvc.perform(get(F + "/notas-fiscais/" + nota).with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTORIZADA"))
                .andExpect(jsonPath("$.numero").value("4321"))
                .andExpect(jsonPath("$.emitidaEm").value(hoje().toString()))
                .andReturn().getResponse().getContentAsString();
        String provisao = JsonPath.read(autorizada, "$.lancamentoTributosId");
        assertThat(provisao).isNotNull();
        mvc.perform(get(F + "/lancamentos/" + provisao).with(financeiro))
                .andExpect(jsonPath("$.valor").value(30.0));
        // Uma nota viva por cobrança.
        mvc.perform(post(F + "/cobrancas/" + cobranca + "/acoes/emitir-nota").with(financeiro))
                .andExpect(status().isUnprocessableContent());

        // O cliente vê a fatura paga com a nota; leitor não entra.
        mvc.perform(get("/api/v1/minha-empresa/faturas").with(cliente(empresa, "CLIENTE_FINANCEIRO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("RECEBIDA"))
                .andExpect(jsonPath("$[0].nota.numero").value("4321"))
                .andExpect(jsonPath("$[0].nota.pdfUrl").value("https://exemplo/nota.pdf"));
        mvc.perform(get("/api/v1/minha-empresa/faturas").with(cliente(empresa, "CLIENTE_LEITOR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/minha-empresa/faturas").with(cliente(UUID.randomUUID(), "CLIENTE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Cancelamento: pedido ao emissor, a prefeitura confirma e a provisão é estornada.
        mvc.perform(com(post(F + "/notas-fiscais/" + nota + "/acoes/cancelar"), financeiro,
                        Map.of("motivo", "Valor errado")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELANDO"));
        webhook(Map.of("event", "INVOICE_CANCELED", "invoice", Map.of("id", "inv_" + nota, "status", "CANCELED")));
        mvc.perform(get(F + "/notas-fiscais/" + nota).with(financeiro))
                .andExpect(jsonPath("$.status").value("CANCELADA"));
        mvc.perform(get(F + "/lancamentos/" + provisao).with(financeiro))
                .andExpect(jsonPath("$.estornadoPor").isNotEmpty());

        // Depois de cancelada, emite de novo à mão.
        mvc.perform(post(F + "/cobrancas/" + cobranca + "/acoes/emitir-nota").with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nota.status").value("AGENDADA"));

        // Cobrança avulsa fora do banco também tem nota: vai ao cliente já cadastrado no banco.
        String avulsa = id(mvc.perform(com(post(F + "/cobrancas"), financeiro, Map.of("empresaId", empresa.toString(),
                        "descricao", "Visita técnica", "valor", 200, "vencimento", hoje().toString())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        banco.recusarProximaNota = true;
        mvc.perform(post(F + "/cobrancas/" + avulsa + "/acoes/emitir-nota").with(financeiro))
                .andExpect(jsonPath("$.nota.status").value("ERRO"))
                .andExpect(jsonPath("$.nota.erro").value("Serviço municipal inválido"));
        String reenviada = mvc.perform(post(F + "/cobrancas/" + avulsa + "/acoes/emitir-nota").with(financeiro))
                .andExpect(jsonPath("$.nota.status").value("AGENDADA"))
                .andReturn().getResponse().getContentAsString();
        String notaAvulsa = JsonPath.read(reenviada, "$.nota.id");
        assertThat(banco.pedidos.get(notaAvulsa).cobrancaIdExterno()).isNull();
        assertThat(banco.pedidos.get(notaAvulsa).clienteIdExterno()).isEqualTo("cus_" + empresa);
        mvc.perform(get(F + "/notas-fiscais").param("empresaId", empresa.toString()).with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        // Regras da NFS-e: só quem configura muda; ISS acima de 5% é recusado.
        mvc.perform(get(F + "/configuracao/nfse").with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emissorConfigurado").value(true));
        configurarNfse(false);
    }

    @Test
    void baixaParcialPerdaEDesfazer() throws Exception {
        UUID empresa = criarEmpresa();
        String cobranca = id(mvc.perform(com(post(F + "/cobrancas"), financeiro, Map.of("empresaId", empresa.toString(),
                        "descricao", "Acordo", "valor", 300, "vencimento", hoje().toString())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(com(post(F + "/cobrancas/" + cobranca + "/acoes/receber-parcial"), financeiro,
                        Map.of("valorRecebido", 100)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andExpect(jsonPath("$.valorBaixado").value(100.0))
                .andExpect(jsonPath("$.saldo").value(200.0));
        mvc.perform(com(post(F + "/cobrancas/" + cobranca + "/acoes/receber-parcial"), financeiro,
                        Map.of("valorRecebido", 200)))
                .andExpect(status().isBadRequest());
        mvc.perform(com(post(F + "/cobrancas/" + cobranca + "/acoes/receber"), financeiro, Map.of()))
                .andExpect(jsonPath("$.status").value("RECEBIDA"))
                .andExpect(jsonPath("$.valorRecebido").value(200.0));
        mvc.perform(com(post(F + "/cobrancas/" + cobranca + "/acoes/desfazer-recebimento"), financeiro, Map.of()))
                .andExpect(status().isBadRequest());
        mvc.perform(com(post(F + "/cobrancas/" + cobranca + "/acoes/desfazer-recebimento"), financeiro,
                        Map.of("motivo", "Lançado na cobrança errada")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andExpect(jsonPath("$.saldo").value(200.0));
        // Com baixa parcial não se cancela.
        mvc.perform(com(post(F + "/cobrancas/" + cobranca + "/acoes/cancelar"), financeiro,
                        Map.of("motivo", "Desistência")))
                .andExpect(status().isUnprocessableContent());

        // Perda: só vencida.
        String vencida = id(mvc.perform(com(post(F + "/cobrancas"), financeiro, Map.of("empresaId",
                        empresa.toString(), "descricao", "Mensalidade antiga", "valor", 250,
                        "vencimento", hoje().minusDays(40).toString())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(com(post(F + "/cobrancas/" + cobranca + "/acoes/baixar-perda"), financeiro,
                        Map.of("motivo", "x")))
                .andExpect(status().isConflict());
        String perdida = mvc.perform(com(post(F + "/cobrancas/" + vencida + "/acoes/baixar-perda"), financeiro,
                        Map.of("motivo", "Empresa fechou")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PERDIDA"))
                .andReturn().getResponse().getContentAsString();
        String lancamento = JsonPath.read(perdida, "$.lancamentoBaixaId");
        mvc.perform(get(F + "/lancamentos/" + lancamento).with(financeiro))
                .andExpect(jsonPath("$.origem").value("PERDA"))
                .andExpect(jsonPath("$.valor").value(250.0));

        // Despesa paga por engano volta a pagar.
        String contas = mvc.perform(get(F + "/contas").with(financeiro)).andReturn().getResponse()
                .getContentAsString();
        String conta = ((List<String>) JsonPath.read(contas, "$[?(@.codigo == '4.1.1.01')].id")).getFirst();
        String despesa = id(mvc.perform(com(post(F + "/despesas"), financeiro, Map.of("descricao", "Licenças",
                        "contaId", conta, "vencimento", hoje().toString(), "valor", 90, "pagaEm", hoje().toString())))
                .andExpect(jsonPath("$.status").value("PAGA")).andReturn().getResponse().getContentAsString());
        mvc.perform(com(post(F + "/despesas/" + despesa + "/acoes/desfazer-pagamento"), financeiro,
                        Map.of("motivo", "Pago duas vezes no sistema")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andExpect(jsonPath("$.lancamentoPagamentoId").doesNotExist());
    }

    @Test
    void encerramentoDoExercicioEFechamentoDoPeriodo() throws Exception {
        int ano = hoje().getYear() - 1;
        reabrirSeEncerrado(ano);
        Map<String, String> contas = contasPorCodigo();
        LocalDate noAno = LocalDate.of(ano, 6, 15);
        // Receita de 1.000 e despesa de 400 no ano passado: lucro de 600 (no mínimo; o banco pode ter mais).
        mvc.perform(com(post(F + "/lancamentos"), financeiro, lancamento(noAno, "Serviço avulso",
                        contas.get("1.1.1.02"), contas.get("3.1.1.01"), 1000)))
                .andExpect(status().isCreated());
        mvc.perform(com(post(F + "/lancamentos"), financeiro, lancamento(noAno, "Aluguel",
                        contas.get("4.2.1.01"), contas.get("1.1.1.02"), 400)))
                .andExpect(status().isCreated());

        // O ano corrente não pode ser encerrado; o financeiro sem configurar não encerra.
        mvc.perform(post(F + "/fechamento/exercicios/" + hoje().getYear() + "/acoes/encerrar").with(admin))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post(F + "/fechamento/exercicios/" + ano + "/acoes/encerrar")
                        .with(operador("PERFORMA_COMERCIAL")))
                .andExpect(status().isForbidden());

        String encerrado = mvc.perform(post(F + "/fechamento/exercicios/" + ano + "/acoes/encerrar").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("ENCERRADO"))
                .andExpect(jsonPath("$.podeReabrir").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(new BigDecimal(JsonPath.read(encerrado, "$.resultado").toString()))
                .isGreaterThanOrEqualTo(new BigDecimal("600"));
        mvc.perform(get(F + "/fechamento").with(financeiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bloqueadoAte").value(LocalDate.of(ano, 12, 31).toString()));

        // Período fechado: nada entra com data no ano encerrado (nem direto no banco).
        mvc.perform(com(post(F + "/lancamentos"), financeiro, lancamento(noAno, "Atrasado",
                        contas.get("1.1.1.02"), contas.get("3.1.1.01"), 10)))
                .andExpect(status().isUnprocessableContent());
        // A DRE do ano mostra o resultado de antes do encerramento; o balancete de 31/12 tem as receitas zeradas.
        String dre = mvc.perform(get(F + "/relatorios/dre").param("de", ano + "-01-01").param("ate", ano + "-12-31")
                        .with(financeiro)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(numero(dre, "$.resultadoLiquido")).isGreaterThanOrEqualTo(600);
        String balancete = mvc.perform(get(F + "/relatorios/balancete").param("de", ano + "-01-01")
                        .param("ate", ano + "-12-31").with(financeiro))
                .andExpect(jsonPath("$.fechado").value(true)).andReturn().getResponse().getContentAsString();
        assertThat(numero(balancete, "$.linhas[?(@.codigo == '3.1.1.01')].saldoAtual")).isZero();

        // Não dá para abrir o período antes do fim do exercício encerrado; fechar um mês do ano atual, sim.
        mvc.perform(com(put(F + "/fechamento/bloqueio"), admin, new HashMap<>(Map.of("ate", ano + "-11-30"))))
                .andExpect(status().isUnprocessableContent());

        // Reabrir estorna a apuração e libera o ano.
        mvc.perform(com(post(F + "/fechamento/exercicios/" + ano + "/acoes/reabrir"), admin, Map.of()))
                .andExpect(status().isBadRequest());
        mvc.perform(com(post(F + "/fechamento/exercicios/" + ano + "/acoes/reabrir"), admin,
                        Map.of("motivo", "Faltou lançar a depreciação")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("REABERTO"));
        mvc.perform(com(post(F + "/lancamentos"), financeiro, lancamento(noAno, "Depreciação",
                        contas.get("4.2.1.01"), contas.get("1.1.1.02"), 10)))
                .andExpect(status().isCreated());
        balancete = mvc.perform(get(F + "/relatorios/balancete").param("de", ano + "-01-01")
                        .param("ate", ano + "-12-31").with(financeiro))
                .andReturn().getResponse().getContentAsString();
        assertThat(numero(balancete, "$.linhas[?(@.codigo == '3.1.1.01')].saldoAtual")).isGreaterThanOrEqualTo(1000);
        mvc.perform(get(F + "/fechamento").with(financeiro))
                .andExpect(jsonPath("$.bloqueadoAte").value(LocalDate.of(ano - 1, 12, 31).toString()));
        mvc.perform(com(put(F + "/fechamento/bloqueio"), admin, new HashMap<>(Map.of())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bloqueadoAte").doesNotExist());
    }

    // ---------------------------------------------------------------- apoio

    private void configurarNfse(boolean ativa) throws Exception {
        String atual = mvc.perform(get(F + "/configuracao/nfse").with(admin)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long versao = ((Number) JsonPath.read(atual, "$.versao")).longValue();
        Map<String, Object> regras = new LinkedHashMap<>();
        regras.put("ativa", ativa);
        regras.put("emitirQuando", "RECEBIMENTO");
        regras.put("emitirDesde", hoje().withDayOfMonth(1).toString());
        regras.put("servicoMunicipalCodigo", "01.07");
        regras.put("servicoMunicipalNome", "Suporte técnico em informática");
        regras.put("descricaoServico", "{{descricao}} - competência {{competencia}}");
        regras.put("iss", 9);
        regras.put("provisionarTributos", true);
        regras.put("aliquotaProvisao", 6);
        mvc.perform(com(put(F + "/configuracao/nfse").header("If-Match", "\"" + versao + "\""), admin, regras))
                .andExpect(status().isBadRequest());
        regras.put("iss", 2);
        mvc.perform(com(put(F + "/configuracao/nfse").header("If-Match", "\"" + versao + "\""), financeiro,
                        regras))
                .andExpect(status().isOk());
        regras.put("ativa", !ativa);
        mvc.perform(com(put(F + "/configuracao/nfse").header("If-Match", "\"" + versao + "\""), admin, regras))
                .andExpect(status().isPreconditionFailed());
    }

    private void reabrirSeEncerrado(int ano) throws Exception {
        String f = mvc.perform(get(F + "/fechamento").with(financeiro)).andReturn().getResponse().getContentAsString();
        List<String> situacao = JsonPath.read(f, "$.exercicios[?(@.ano == " + ano + ")].situacao");
        if (situacao.contains("ENCERRADO")) {
            mvc.perform(com(post(F + "/fechamento/exercicios/" + ano + "/acoes/reabrir"), admin,
                    Map.of("motivo", "teste"))).andExpect(status().isOk());
        }
        mvc.perform(com(put(F + "/fechamento/bloqueio"), admin, new HashMap<>(Map.of())));
    }

    private void webhook(Map<String, Object> corpo) throws Exception {
        mvc.perform(post("/api/v1/publico/financeiro/asaas").header("asaas-access-token", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corpo)))
                .andExpect(status().isOk());
    }

    private UUID criarEmpresa() throws Exception {
        String body = mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"" + DocumentosDeTeste.cnpj()
                                + "\",\"razaoSocial\":\"Notas Teste Ltda\",\"enderecos\":[{\"tipo\":\"SEDE\","
                                + "\"cep\":\"01310-100\",\"logradouro\":\"Avenida Paulista\",\"numero\":\"1000\","
                                + "\"bairro\":\"Bela Vista\",\"municipio\":\"São Paulo\",\"uf\":\"SP\"}]}"))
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

    private static Map<String, Object> lancamento(LocalDate data, String historico, String debito, String credito,
                                                  double valor) {
        Map<String, Object> l = new LinkedHashMap<>();
        l.put("data", data.toString());
        l.put("historico", historico);
        l.put("partidas", List.of(Map.of("contaId", debito, "lado", "D", "valor", valor),
                Map.of("contaId", credito, "lado", "C", "valor", valor)));
        return l;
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

    /** Banco e emissor de notas no lugar do Asaas. */
    @TestConfiguration
    static class Simulados {

        @Bean
        BancoSimulado bancoSimulado() {
            return new BancoSimulado();
        }

        @Bean
        EmissorSimulado emissorSimulado() {
            return new EmissorSimulado();
        }
    }

    static class BancoSimulado implements GatewayDeCobranca {

        @Override
        public Gateway tipo() {
            return Gateway.ASAAS;
        }

        @Override
        public boolean configurado() {
            return true;
        }

        @Override
        public String cadastrarCliente(Pagador pagador) {
            return "cus_" + pagador.empresaId();
        }

        @Override
        public Emitida emitir(String clienteId, Cobranca cobranca, ConfiguracaoFinanceira config) {
            return new Emitida("pay_" + cobranca.id(), "https://exemplo/pagar/" + cobranca.id());
        }

        @Override
        public Situacao consultar(String idExterno) {
            return new Situacao(StatusDaCobranca.PENDENTE, null, null, null);
        }

        @Override
        public void cancelar(String idExterno) {
        }

        @Override
        public boolean webhookAutentico(String token) {
            return TOKEN.equals(token);
        }
    }

    /** Guarda o que recebeu e responde como o Asaas (agendada; cancelamento em processamento). */
    static class EmissorSimulado implements EmissorDeNotas {

        final Map<String, Pedido> pedidos = new ConcurrentHashMap<>();
        final Map<String, StatusDaNota> notas = new ConcurrentHashMap<>();
        volatile boolean recusarProximaNota;

        @Override
        public Gateway tipo() {
            return Gateway.ASAAS;
        }

        @Override
        public boolean configurado() {
            return true;
        }

        @Override
        public SituacaoDaNota emitir(Pedido pedido, ConfiguracaoNfse config) {
            if (recusarProximaNota) {
                recusarProximaNota = false;
                throw new GatewayDeCobranca.FalhaNoGateway("Serviço municipal inválido");
            }
            pedidos.put(pedido.referencia(), pedido);
            notas.put("inv_" + pedido.referencia(), StatusDaNota.AGENDADA);
            return situacao("inv_" + pedido.referencia());
        }

        @Override
        public SituacaoDaNota consultar(String idExterno) {
            return situacao(idExterno);
        }

        @Override
        public SituacaoDaNota cancelar(String idExterno) {
            notas.put(idExterno, StatusDaNota.CANCELANDO);
            return situacao(idExterno);
        }

        private SituacaoDaNota situacao(String id) {
            return new SituacaoDaNota(id, notas.getOrDefault(id, StatusDaNota.AGENDADA), null, null, null, null, null,
                    null);
        }
    }
}
