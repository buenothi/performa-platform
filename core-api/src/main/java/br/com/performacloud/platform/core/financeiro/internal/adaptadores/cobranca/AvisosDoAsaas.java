package br.com.performacloud.platform.core.financeiro.internal.adaptadores.cobranca;

import java.util.Map;
import java.util.Set;

import br.com.performacloud.platform.core.financeiro.internal.aplicacao.GatewayDeCobranca.Situacao;

/** Lê o corpo do webhook do Asaas: {@code {"event": "PAYMENT_RECEIVED", "payment": {...}}}. */
public final class AvisosDoAsaas {

    /** Eventos que mudam algo aqui; os outros só confirmam recebimento. */
    private static final Set<String> INTERESSAM = Set.of("PAYMENT_RECEIVED", "PAYMENT_CONFIRMED", "PAYMENT_OVERDUE",
            "PAYMENT_DELETED", "PAYMENT_RECEIVED_IN_CASH");

    private AvisosDoAsaas() {
    }

    /** @param idExterno e situacao nulos quando o evento não interessa */
    public record Aviso(String evento, String idExterno, Situacao situacao) {
    }

    @SuppressWarnings("unchecked")
    public static Aviso ler(Map<String, Object> corpo) {
        String evento = corpo == null ? null : (String) corpo.get("event");
        Object pagamento = corpo == null ? null : corpo.get("payment");
        if (evento == null || !INTERESSAM.contains(evento) || !(pagamento instanceof Map<?, ?> p)
                || p.get("id") == null) {
            return new Aviso(evento, null, null);
        }
        Map<String, Object> mapa = (Map<String, Object>) p;
        return new Aviso(evento, String.valueOf(mapa.get("id")), Asaas.situacao(mapa, evento));
    }
}
