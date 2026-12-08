package br.com.performacloud.platform.core.contratos.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PorExtensoTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "0|zero",
            "1|um",
            "12|doze",
            "21|vinte e um",
            "100|cem",
            "101|cento e um",
            "999|novecentos e noventa e nove",
            "1000|mil",
            "1001|mil e um",
            "1200|mil e duzentos",
            "1250|mil duzentos e cinquenta",
            "2000|dois mil",
            "1000000|um milhão",
            "1500000|um milhão e quinhentos mil",
            "2000100|dois milhões e cem",
            "1234567|um milhão, duzentos e trinta e quatro mil quinhentos e sessenta e sete"})
    void numeros(long n, String esperado) {
        assertThat(PorExtenso.numero(n)).isEqualTo(esperado);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "1.00|um real",
            "2.00|dois reais",
            "0.01|um centavo",
            "0.50|cinquenta centavos",
            "1250.00|mil duzentos e cinquenta reais",
            "1200.50|mil e duzentos reais e cinquenta centavos",
            "1000000.00|um milhão de reais",
            "2500000.00|dois milhões e quinhentos mil reais"})
    void reais(String valor, String esperado) {
        assertThat(PorExtenso.reais(new BigDecimal(valor))).isEqualTo(esperado);
    }
}
