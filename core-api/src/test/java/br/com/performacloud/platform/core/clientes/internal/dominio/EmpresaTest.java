package br.com.performacloud.platform.core.clientes.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Regras do agregado Empresa, sem Spring nem banco. */
class EmpresaTest {

    private static final Instant AGORA = Instant.parse("2026-12-07T12:00:00Z");
    private static final Endereco SEDE = new Endereco(TipoEndereco.SEDE, "01310-100", "Av. Paulista", "1000", "",
            "Bela Vista", "São Paulo", "3550308", "sp");

    private static DadosCadastrais dados(String razao, List<Endereco> enderecos) {
        return new DadosCadastrais(razao, null, null, null, Segmento.ADVOCACIA, Porte.EPP, 5, Origem.INDICACAO,
                enderecos);
    }

    @Test
    void empresaNovaComecaComoLeadComTipoPeloDocumento() {
        Empresa e = Empresa.nova(UUID.randomUUID(), new Documento("11.222.333/0001-81"), dados("Exemplo", List.of()),
                "u1", AGORA);

        assertThat(e.estagio()).isEqualTo(Estagio.LEAD);
        assertThat(e.tipoPessoa()).isEqualTo(TipoPessoa.PJ);
        assertThat(e.documento()).isEqualTo("11222333000181");
    }

    @Test
    void atualizacaoDevolveSoOsCamposQueMudaram() {
        Empresa e = Empresa.nova(UUID.randomUUID(), new Documento("11222333000181"), dados("Exemplo", List.of()),
                "u1", AGORA);

        List<String> campos = e.atualizar(dados("Exemplo Ltda", List.of(SEDE)), "u2", AGORA.plusSeconds(60));

        assertThat(campos).containsExactly("razaoSocial", "enderecos");
        assertThat(e.atualizadoPor()).isEqualTo("u2");
        assertThat(e.atualizar(dados("Exemplo Ltda", List.of(SEDE)), "u2", AGORA)).isEmpty();
    }

    @Test
    void recusaDoisEnderecosDoMesmoTipoERazaoSocialVazia() {
        Empresa e = Empresa.nova(UUID.randomUUID(), new Documento("11222333000181"), dados("Exemplo", List.of()),
                "u1", AGORA);

        assertThatThrownBy(() -> e.atualizar(dados("Exemplo", List.of(SEDE, SEDE)), "u1", AGORA))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> e.atualizar(dados(" ", List.of()), "u1", AGORA))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void enderecoNormalizaNaConstrucao() {
        assertThat(SEDE.cep()).isEqualTo("01310100");
        assertThat(SEDE.uf()).isEqualTo("SP");
        assertThat(SEDE.complemento()).isNull();
        assertThatThrownBy(() -> new Endereco(TipoEndereco.SEDE, "123", "Rua", "1", null, null, "SP", null, "SP"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
