package br.com.performacloud.platform.core.clientes.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DocumentoTest {

    @ParameterizedTest
    @ValueSource(strings = {"11.222.333/0001-81", "11222333000181"})
    void aceitaCnpjValidoComOuSemMascara(String cnpj) {
        Documento documento = new Documento(cnpj);
        assertThat(documento.numero()).isEqualTo("11222333000181");
        assertThat(documento.tipo()).isEqualTo(TipoPessoa.PJ);
    }

    @ParameterizedTest
    @ValueSource(strings = {"529.982.247-25", "52998224725"})
    void aceitaCpfValido(String cpf) {
        assertThat(new Documento(cpf).tipo()).isEqualTo(TipoPessoa.PF);
    }

    @ParameterizedTest
    @ValueSource(strings = {"11222333000182", "00000000000000", "11111111111", "123", ""})
    void recusaDocumentoInvalido(String documento) {
        assertThatThrownBy(() -> new Documento(documento)).isInstanceOf(DocumentoInvalidoException.class);
    }
}
