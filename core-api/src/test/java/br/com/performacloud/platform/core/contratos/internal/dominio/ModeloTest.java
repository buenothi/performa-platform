package br.com.performacloud.platform.core.contratos.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ModeloTest {

    private static final Instant AGORA = Instant.parse("2026-12-08T12:00:00Z");

    @Test
    void publicarCongelaORascunhoComoVersaoNumerada() {
        Modelo m = Modelo.novo(UUID.randomUUID(), "Contrato padrão", null, "<p>{{empresa.razao_social}}</p>", "ana",
                AGORA);
        assertThat(m.temRascunho()).isTrue();

        VersaoDoModelo v1 = m.publicar(UUID.randomUUID(), refs("empresa.razao_social", "manual.prazo"), "ana", AGORA);

        assertThat(v1.numero()).isEqualTo(1);
        assertThat(v1.variaveisManuais()).containsExactly("prazo");
        assertThat(m.temRascunho()).isFalse();
        assertThat(m.corpoEmEdicao()).isEqualTo("<p>{{empresa.razao_social}}</p>");

        m.editar("Contrato padrão", null, "<p>novo</p>", "ana", AGORA);
        assertThat(m.publicar(UUID.randomUUID(), refs(), "ana", AGORA).numero()).isEqualTo(2);
        assertThat(m.versoes()).extracting(VersaoDoModelo::corpo).containsExactly("<p>{{empresa.razao_social}}</p>",
                "<p>novo</p>");
    }

    @Test
    void recusaVariavelForaDoCatalogo() {
        Modelo m = Modelo.novo(UUID.randomUUID(), "X", null, "<p>{{empresa.cnpj}}</p>", "ana", AGORA);

        assertThatThrownBy(() -> m.publicar(UUID.randomUUID(), refs("empresa.cnpj", "descricao", "itens"), "ana",
                AGORA))
                .isInstanceOfSatisfying(ModeloInvalidoException.class,
                        e -> assertThat(e.problemas()).containsExactly("Variável desconhecida: {{empresa.cnpj}}"));
        assertThat(m.versoes()).isEmpty();
    }

    @Test
    void salvarIgualAoPublicadoNaoCriaRascunho() {
        Modelo m = Modelo.novo(UUID.randomUUID(), "X", null, "<p>a</p>", "ana", AGORA);
        m.publicar(UUID.randomUUID(), refs(), "ana", AGORA);

        m.editar("X renomeado", null, "<p>a</p>", "ana", AGORA);

        assertThat(m.temRascunho()).isFalse();
        assertThat(m.nome()).isEqualTo("X renomeado");
        assertThatThrownBy(() -> m.publicar(UUID.randomUUID(), refs(), "ana", AGORA))
                .isInstanceOf(IllegalStateException.class);
    }

    private static LinkedHashSet<String> refs(String... nomes) {
        return new LinkedHashSet<>(List.of(nomes));
    }
}
