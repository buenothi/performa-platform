package br.com.performacloud.platform.core.financeiro.internal.adaptadores.cobranca;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import br.com.performacloud.platform.core.financeiro.internal.aplicacao.EmissorDeNotas;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.GatewayDeCobranca.FalhaNoGateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoNfse;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Gateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal.SituacaoDaNota;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaNota;

/**
 * NFS-e pelo Asaas (API v3 /invoices). O Asaas emite na prefeitura configurada na conta (Minha conta &gt; Notas
 * fiscais): em São Paulo, a Nota Fiscal Paulistana para Lucro Presumido ou Real; para Simples Nacional (desde
 * 01/11/2026) e MEI, o Emissor Nacional. A nota é agendada e em seguida autorizada, para sair na hora.
 */
@Component
class AsaasNotas implements EmissorDeNotas {

    private static final Logger LOG = LoggerFactory.getLogger(AsaasNotas.class);

    private final Asaas asaas;

    AsaasNotas(Asaas asaas) {
        this.asaas = asaas;
    }

    @Override
    public Gateway tipo() {
        return Gateway.ASAAS;
    }

    @Override
    public boolean configurado() {
        return asaas.configurado();
    }

    @Override
    public SituacaoDaNota emitir(Pedido p, ConfiguracaoNfse c) {
        Map<String, Object> r = asaas.post("/invoices", corpo(p, c));
        String id = r.get("id") == null ? null : r.get("id").toString();
        if (id == null) {
            throw new FalhaNoGateway("Resposta do Asaas sem id da nota");
        }
        try {
            return situacao(asaas.post("/invoices/{id}/authorize", Map.of(), id), null);
        } catch (FalhaNoGateway e) {
            // A nota já existe no Asaas, agendada: ele emite na data efetiva. Não pode virar erro aqui, senão o
            // reenvio criaria outra.
            LOG.warn("Nota {} agendada no Asaas, mas a autorização imediata falhou: {}", id, e.getMessage());
            return situacao(r, null);
        }
    }

    @Override
    public SituacaoDaNota consultar(String idExterno) {
        return situacao(asaas.get("/invoices/{id}", idExterno), null);
    }

    @Override
    public SituacaoDaNota cancelar(String idExterno) {
        return situacao(asaas.post("/invoices/{id}/cancel", Map.of(), idExterno), null);
    }

    static Map<String, Object> corpo(Pedido p, ConfiguracaoNfse c) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        if (p.cobrancaIdExterno() != null) {
            corpo.put("payment", p.cobrancaIdExterno());
        } else {
            corpo.put("customer", p.clienteIdExterno());
        }
        corpo.put("serviceDescription", p.descricao());
        // O Asaas exige observações; sem texto configurado, vai a descrição.
        corpo.put("observations", c.observacoes() != null ? c.observacoes() : p.descricao());
        corpo.put("externalReference", p.referencia());
        corpo.put("value", p.valor());
        corpo.put("deductions", BigDecimal.ZERO);
        corpo.put("effectiveDate", p.data().toString());
        if (c.servicoMunicipalId() != null) {
            corpo.put("municipalServiceId", c.servicoMunicipalId());
        }
        if (c.servicoMunicipalCodigo() != null) {
            corpo.put("municipalServiceCode", c.servicoMunicipalCodigo());
        }
        if (c.servicoMunicipalNome() != null) {
            corpo.put("municipalServiceName", c.servicoMunicipalNome());
        }
        corpo.put("updatePayment", false);
        Map<String, Object> tributos = new LinkedHashMap<>();
        // ISS retido pelo tomador não é tratado na contabilidade daqui: a nota sai sempre sem retenção.
        tributos.put("retainIss", false);
        tributos.put("iss", c.iss());
        tributos.put("cofins", c.cofins());
        tributos.put("csll", c.csll());
        tributos.put("inss", c.inss());
        tributos.put("ir", c.ir());
        tributos.put("pis", c.pis());
        // Reforma tributária (IBS/CBS): só vai o que estiver preenchido.
        poe(tributos, "nbsCode", c.nbsCodigo());
        poe(tributos, "taxSituationCode", c.situacaoTributaria());
        poe(tributos, "taxClassificationCode", c.classificacaoTributaria());
        poe(tributos, "operationIndicatorCode", c.indicadorOperacao());
        corpo.put("taxes", tributos);
        return corpo;
    }

    /**
     * Situação de uma nota do Asaas (resposta da API ou {@code invoice} do webhook).
     *
     * @param evento evento do webhook (ex.: INVOICE_AUTHORIZED), ou nulo
     */
    static SituacaoDaNota situacao(Map<String, Object> nota, String evento) {
        String status = String.valueOf(nota.get("status"));
        StatusDaNota s = switch (status) {
            case "AUTHORIZED", "CANCELLATION_DENIED" -> StatusDaNota.AUTORIZADA;
            case "PROCESSING_CANCELLATION" -> StatusDaNota.CANCELANDO;
            case "CANCELED", "CANCELLED" -> StatusDaNota.CANCELADA;
            case "ERROR" -> StatusDaNota.ERRO;
            default -> StatusDaNota.AGENDADA;
        };
        String mensagem = texto(nota.get("statusDescription"));
        if ("CANCELLATION_DENIED".equals(status) || "INVOICE_CANCELLATION_DENIED".equals(evento)) {
            mensagem = "A prefeitura negou o cancelamento" + (mensagem == null ? "" : ": " + mensagem);
        }
        LocalDate emitida = null;
        String data = texto(nota.get("effectiveDate"));
        if (s == StatusDaNota.AUTORIZADA && data != null) {
            emitida = LocalDate.parse(data.length() > 10 ? data.substring(0, 10) : data);
        }
        return new SituacaoDaNota(texto(nota.get("id")), s, texto(nota.get("number")),
                texto(nota.get("validationCode")), texto(nota.get("pdfUrl")), texto(nota.get("xmlUrl")), emitida,
                mensagem);
    }

    private static void poe(Map<String, Object> mapa, String campo, String valor) {
        if (valor != null) {
            mapa.put(campo, valor);
        }
    }

    private static String texto(Object v) {
        return v == null || v.toString().isBlank() ? null : v.toString();
    }
}
