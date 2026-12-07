package br.com.performacloud.platform.core.contatos.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CpfTest {

    @Test
    void aceitaCpfValidoComOuSemPontuacao() {
        assertThat(Cpf.validar("529.982.247-25")).isEqualTo("52998224725");
        assertThat(Cpf.validar("52998224725")).isEqualTo("52998224725");
    }

    @Test
    void recusaDigitoErradoERepetido() {
        assertThatThrownBy(() -> Cpf.validar("529.982.247-26")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Cpf.validar("111.111.111-11")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Cpf.validar("1234")).isInstanceOf(IllegalArgumentException.class);
    }
}
