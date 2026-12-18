package br.com.performacloud.platform.core.financeiro.internal.adaptadores.cobranca;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.Test;

import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaCobranca;

class AvisosDoAsaasTest {

    @Test
    void pagamentoRecebidoTrazDataValorELiquido() {
        AvisosDoAsaas.Aviso a = AvisosDoAsaas.ler(Map.of("event", "PAYMENT_RECEIVED", "payment", Map.of("id", "pay_123",
                "status", "RECEIVED", "value", 1262.5, "netValue", 1260.51, "paymentDate", "2026-12-12")));
        assertThat(a.idExterno()).isEqualTo("pay_123");
        assertThat(a.situacao().status()).isEqualTo(StatusDaCobranca.RECEBIDA);
        assertThat(a.situacao().pagoEm()).isEqualTo(LocalDate.of(2026, 12, 12));
        assertThat(a.situacao().valorPago()).isEqualByComparingTo("1262.5");
        assertThat(a.situacao().valorLiquido()).isEqualByComparingTo("1260.51");
    }

    @Test
    void vencidaExcluidaEEventosQueNaoInteressam() {
        assertThat(AvisosDoAsaas.ler(Map.of("event", "PAYMENT_OVERDUE", "payment", Map.of("id", "p", "status",
                "OVERDUE"))).situacao().status()).isEqualTo(StatusDaCobranca.VENCIDA);
        assertThat(AvisosDoAsaas.ler(Map.of("event", "PAYMENT_DELETED", "payment", Map.of("id", "p", "status",
                "PENDING"))).situacao().status()).isEqualTo(StatusDaCobranca.CANCELADA);
        assertThat(AvisosDoAsaas.ler(Map.of("event", "PAYMENT_CREATED", "payment", Map.of("id", "p"))).idExterno())
                .isNull();
        assertThat(AvisosDoAsaas.ler(Map.of()).idExterno()).isNull();
    }
}
