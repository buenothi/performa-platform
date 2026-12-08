package br.com.performacloud.platform.core.contratos.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class FormatosTest {

    @Test
    void formataMoedaDocumentoEDatas() {
        assertThat(Formatos.moeda(new BigDecimal("1234.5"))).isEqualTo("R$ 1.234,50");
        assertThat(Formatos.moeda(null)).isEmpty();
        assertThat(Formatos.documento("11222333000181")).isEqualTo("11.222.333/0001-81");
        assertThat(Formatos.documento("12345678909")).isEqualTo("123.456.789-09");
        assertThat(Formatos.cep("01001000")).isEqualTo("01001-000");
        assertThat(Formatos.data(LocalDate.of(2027, 1, 5))).isEqualTo("05/01/2027");
        assertThat(Formatos.dataPorExtenso(LocalDate.of(2026, 12, 8))).isEqualTo("8 de dezembro de 2026");
        assertThat(Formatos.dataPorExtenso(LocalDate.of(2027, 3, 1))).isEqualTo("1º de março de 2027");
        assertThat(Formatos.dataDe("2027-01-05")).isEqualTo(LocalDate.of(2027, 1, 5));
    }
}
