package br.com.performacloud.platform.core.financeiro.internal.adaptadores.cobranca;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import br.com.performacloud.platform.core.configuracoes.Integracoes;
import br.com.performacloud.platform.core.configuracoes.Integracoes.Credenciais;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.GatewayDeCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Cobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoFinanceira;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Gateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaCobranca;

/**
 * Asaas (API v3): cadastra o cliente, cria a cobrança (boleto, Pix ou cartão, ou deixa o cliente escolher), consulta e
 * cancela. A chave e o token do webhook ficam em Configurações &gt; Integrações &gt; Asaas; o ambiente (sandbox ou
 * produção) escolhe o endereço. O próprio Asaas manda a cobrança por e-mail ao cliente.
 */
@Component
class Asaas implements GatewayDeCobranca {

    private static final ParameterizedTypeReference<Map<String, Object>> MAPA = new ParameterizedTypeReference<>() {
    };

    private final Integracoes integracoes;
    private final String urlProducao;
    private final String urlSandbox;
    private final RestClient http;

    Asaas(Integracoes integracoes,
          @Value("${performa.financeiro.asaas.url-producao:https://api.asaas.com/v3}") String urlProducao,
          @Value("${performa.financeiro.asaas.url-sandbox:https://api-sandbox.asaas.com/v3}") String urlSandbox) {
        this.integracoes = integracoes;
        this.urlProducao = urlProducao;
        this.urlSandbox = urlSandbox;
        HttpClient cliente = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(cliente);
        fabrica.setReadTimeout(Duration.ofSeconds(30));
        this.http = RestClient.builder().requestFactory(fabrica).build();
    }

    @Override
    public Gateway tipo() {
        return Gateway.ASAAS;
    }

    @Override
    public boolean configurado() {
        return credenciais().map(c -> c.valores().get("api_key") != null).orElse(false);
    }

    @Override
    public String cadastrarCliente(Pagador p) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("name", p.nome());
        corpo.put("cpfCnpj", p.documento());
        if (p.email() != null) {
            corpo.put("email", p.email());
        }
        if (p.cep() != null) {
            corpo.put("postalCode", p.cep());
            corpo.put("addressNumber", p.numero());
        }
        corpo.put("externalReference", p.empresaId().toString());
        return texto(post("/customers", corpo), "id");
    }

    @Override
    public Emitida emitir(String clienteId, Cobranca c, ConfiguracaoFinanceira config) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("customer", clienteId);
        corpo.put("billingType", switch (c.forma()) {
            case BOLETO -> "BOLETO";
            case PIX -> "PIX";
            case CARTAO -> "CREDIT_CARD";
            case INDEFINIDA -> "UNDEFINED";
        });
        corpo.put("value", c.valor());
        corpo.put("dueDate", c.vencimento().toString());
        corpo.put("description", c.descricao());
        corpo.put("externalReference", c.id().toString());
        if (config != null) {
            corpo.put("fine", Map.of("value", config.multaPercentual()));
            corpo.put("interest", Map.of("value", config.jurosMensal()));
        }
        Map<String, Object> r = post("/payments", corpo);
        return new Emitida(texto(r, "id"), (String) r.get("invoiceUrl"));
    }

    @Override
    public Situacao consultar(String idExterno) {
        return situacao(chamar(() -> http.get().uri(url() + "/payments/{id}", idExterno)
                .header("access_token", chave()).retrieve().body(MAPA)), null);
    }

    @Override
    public void cancelar(String idExterno) {
        chamar(() -> http.delete().uri(url() + "/payments/{id}", idExterno).header("access_token", chave())
                .retrieve().body(MAPA));
    }

    @Override
    public boolean webhookAutentico(String token) {
        String esperado = credenciais().map(c -> c.valores().get("token_webhook")).orElse(null);
        if (esperado == null || token == null) {
            return false;
        }
        return MessageDigest.isEqual(esperado.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Situação de um pagamento do Asaas (resposta da consulta ou {@code payment} do webhook).
     *
     * @param evento evento do webhook (ex.: PAYMENT_DELETED), ou nulo na consulta
     */
    static Situacao situacao(Map<String, Object> pagamento, String evento) {
        if (Boolean.TRUE.equals(pagamento.get("deleted")) || "PAYMENT_DELETED".equals(evento)) {
            return new Situacao(StatusDaCobranca.CANCELADA, null, null, null);
        }
        String status = String.valueOf(pagamento.get("status"));
        StatusDaCobranca s = switch (status) {
            case "RECEIVED", "CONFIRMED", "RECEIVED_IN_CASH" -> StatusDaCobranca.RECEBIDA;
            case "OVERDUE" -> StatusDaCobranca.VENCIDA;
            default -> StatusDaCobranca.PENDENTE;
        };
        LocalDate pagoEm = data(pagamento.get("paymentDate")).or(() -> data(pagamento.get("clientPaymentDate")))
                .or(() -> data(pagamento.get("confirmedDate"))).orElse(null);
        return new Situacao(s, pagoEm, numero(pagamento.get("value")), numero(pagamento.get("netValue")));
    }

    /** GET num caminho da API (para o emissor de notas, que usa a mesma conta). */
    Map<String, Object> get(String caminho, Object... variaveis) {
        return chamar(() -> http.get().uri(url() + caminho, variaveis).header("access_token", chave()).retrieve()
                .body(MAPA));
    }

    Map<String, Object> post(String caminho, Map<String, Object> corpo, Object... variaveis) {
        return chamar(() -> http.post().uri(url() + caminho, variaveis).header("access_token", chave())
                .contentType(MediaType.APPLICATION_JSON).body(corpo).retrieve().body(MAPA));
    }

    private Map<String, Object> post(String caminho, Map<String, Object> corpo) {
        return chamar(() -> http.post().uri(url() + caminho).header("access_token", chave())
                .contentType(MediaType.APPLICATION_JSON).body(corpo).retrieve().body(MAPA));
    }

    private Map<String, Object> chamar(java.util.function.Supplier<Map<String, Object>> chamada) {
        try {
            Map<String, Object> r = chamada.get();
            return r == null ? Map.of() : r;
        } catch (RestClientResponseException e) {
            throw new FalhaNoGateway("Asaas recusou (" + e.getStatusCode().value() + "): "
                    + resumo(e.getResponseBodyAsString()), e);
        } catch (RestClientException e) {
            throw new FalhaNoGateway("Asaas não respondeu: " + e.getMessage(), e);
        }
    }

    /** A mensagem de erro do Asaas vem em {"errors":[{"code":..., "description":...}]}. */
    private static String resumo(String corpo) {
        if (corpo == null) {
            return "";
        }
        int i = corpo.indexOf("\"description\"");
        if (i >= 0) {
            int ini = corpo.indexOf('"', corpo.indexOf(':', i) + 1);
            int fim = corpo.indexOf('"', ini + 1);
            if (ini > 0 && fim > ini) {
                return corpo.substring(ini + 1, fim);
            }
        }
        return corpo.length() > 300 ? corpo.substring(0, 300) : corpo;
    }

    private Optional<Credenciais> credenciais() {
        return integracoes.ativa("ASAAS");
    }

    private String chave() {
        return credenciais().map(c -> c.valores().get("api_key"))
                .orElseThrow(() -> new FalhaNoGateway("Asaas não está configurado em Configurações > Integrações"));
    }

    private String url() {
        return credenciais().map(c -> "PRODUCAO".equals(c.ambiente()) ? urlProducao : urlSandbox).orElse(urlSandbox);
    }

    private static String texto(Map<String, Object> r, String campo) {
        Object v = r.get(campo);
        if (v == null) {
            throw new FalhaNoGateway("Resposta do Asaas sem " + campo);
        }
        return v.toString();
    }

    private static Optional<LocalDate> data(Object v) {
        return v == null || v.toString().isBlank() ? Optional.empty() : Optional.of(LocalDate.parse(v.toString()));
    }

    private static BigDecimal numero(Object v) {
        return v == null ? null : new BigDecimal(v.toString());
    }
}
