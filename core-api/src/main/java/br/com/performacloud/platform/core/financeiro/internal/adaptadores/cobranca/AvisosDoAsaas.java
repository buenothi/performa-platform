package br.com.performacloud.platform.core.financeiro.internal.adaptadores.cobranca;

import java.util.Map;
import java.util.Set;

import br.com.performacloud.platform.core.financeiro.internal.aplicacao.GatewayDeCobranca.Situacao;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal.SituacaoDaNota;

/**
 * Lê o corpo do webhook do Asaas: {@code {"event": "PAYMENT_RECEIVED", "payment": {...}}} para cobranças e
 * {@code {"event": "INVOICE_AUTHORIZED", "invoice": {...}}} para notas fiscais.
 */
public final class AvisosDoAsaas {

    /** Eventos que mudam algo aqui; os outros só confirmam recebimento. */
    private static final Set<String> INTERESSAM = Set.of("PAYMENT_RECEIVED", "PAYMENT_CONFIRMED", "PAYMENT_OVERDUE",
            "PAYMENT_DELETED", "PAYMENT_RECEIVED_IN_CASH");

    private AvisosDoAsaas() {
    }

    /**
     * @param idExterno e situacao da cobrança, nulos quando o evento não é de cobrança ou não interessa
     * @param idNota    e situacaoDaNota, nulos quando o evento não é de nota fiscal
     */
    public record Aviso(String evento, String idExterno, Situacao situacao, String idNota,
                        SituacaoDaNota situacaoDaNota) {

        Aviso(String evento, String idExterno, Situacao situacao) {
            this(evento, idExterno, situacao, null, null);
        }
    }

    @SuppressWarnings("unchecked")
    public static Aviso ler(Map<String, Object> corpo) {
        String evento = corpo == null ? null : (String) corpo.get("event");
        if (evento != null && evento.startsWith("INVOICE_") && corpo.get("invoice") instanceof Map<?, ?> n
                && n.get("id") != null) {
            Map<String, Object> nota = (Map<String, Object>) n;
            return new Aviso(evento, null, null, String.valueOf(nota.get("id")), AsaasNotas.situacao(nota, evento));
        }
        Object pagamento = corpo == null ? null : corpo.get("payment");
        if (evento == null || !INTERESSAM.contains(evento) || !(pagamento instanceof Map<?, ?> p)
                || p.get("id") == null) {
            return new Aviso(evento, null, null);
        }
        Map<String, Object> mapa = (Map<String, Object>) p;
        return new Aviso(evento, String.valueOf(mapa.get("id")), Asaas.situacao(mapa, evento));
    }
}
