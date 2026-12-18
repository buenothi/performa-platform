package br.com.performacloud.platform.core.financeiro.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import org.junit.jupiter.api.Test;

class CalendarioDeFaturamentoTest {

    private static ConfiguracaoFinanceira config(LocalDate desde) {
        return new ConfiguracaoFinanceira(10, 10, FormaDePagamento.BOLETO, new BigDecimal("2"), BigDecimal.ONE, desde,
                true, null, null, 0);
    }

    @Test
    void geraComAntecedenciaEDentroDaVigencia() {
        ConfiguracaoFinanceira c = config(LocalDate.of(2026, 1, 1));
        // Vigência de março a maio; hoje 31/03: março (vence 10/03) e abril (gera em 31/03) já devem existir.
        assertThat(CalendarioDeFaturamento.competenciasDevidas(LocalDate.of(2026, 3, 15), LocalDate.of(2026, 5, 14),
                false, c, LocalDate.of(2026, 3, 31))).containsExactly(YearMonth.of(2026, 3), YearMonth.of(2026, 4));
        // Em 30/03, abril ainda não.
        assertThat(CalendarioDeFaturamento.competenciasDevidas(LocalDate.of(2026, 3, 15), LocalDate.of(2026, 5, 14),
                false, c, LocalDate.of(2026, 3, 30))).containsExactly(YearMonth.of(2026, 3));
        // Fim da vigência em maio: junho nunca.
        assertThat(CalendarioDeFaturamento.competenciasDevidas(LocalDate.of(2026, 3, 15), LocalDate.of(2026, 5, 14),
                false, c, LocalDate.of(2026, 9, 1))).hasSize(3);
        // Renovação automática: continua.
        assertThat(CalendarioDeFaturamento.competenciasDevidas(LocalDate.of(2026, 3, 15), LocalDate.of(2026, 5, 14),
                true, c, LocalDate.of(2026, 9, 1))).hasSize(7);
    }

    @Test
    void naoFaturaOPassadoAntesDeLigar() {
        ConfiguracaoFinanceira c = config(LocalDate.of(2026, 12, 5));
        assertThat(c.faturarDesde()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(CalendarioDeFaturamento.competenciasDevidas(LocalDate.of(2025, 6, 1), null, true, c,
                LocalDate.of(2026, 12, 17))).containsExactly(YearMonth.of(2026, 12));
    }
}
