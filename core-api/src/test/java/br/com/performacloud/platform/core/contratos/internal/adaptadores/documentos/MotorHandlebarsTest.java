package br.com.performacloud.platform.core.contratos.internal.adaptadores.documentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import br.com.performacloud.platform.core.contratos.internal.dominio.CatalogoDeVariaveis;
import br.com.performacloud.platform.core.contratos.internal.dominio.ModeloInvalidoException;

class MotorHandlebarsTest {

    private final MotorHandlebars motor = new MotorHandlebars();

    @Test
    void encontraAsVariaveisSemOsHelpers() {
        String corpo = """
                <p>{{empresa.razao_social}}, {{documento empresa.documento}}</p>
                {{#if contrato.fidelidade_meses}}<p>Fidelidade</p>{{/if}}
                <table>{{#each itens}}<tr><td>{{descricao}}</td><td>{{moeda valor_mensal}}</td></tr>{{/each}}</table>
                <p>{{manual.prazo}}</p>
                """;

        assertThat(motor.referencias(corpo)).containsExactlyInAnyOrder("empresa.razao_social", "empresa.documento",
                "contrato.fidelidade_meses", "itens", "descricao", "valor_mensal", "manual.prazo");
        assertThat(CatalogoDeVariaveis.desconhecidas(motor.referencias(corpo))).isEmpty();
    }

    @Test
    void recusaHtmlCruParciaisESintaxeQuebrada() {
        assertThatThrownBy(() -> motor.referencias("{{{empresa.razao_social}}}"))
                .isInstanceOf(ModeloInvalidoException.class);
        assertThatThrownBy(() -> motor.referencias("{{> outro}}")).isInstanceOf(ModeloInvalidoException.class);
        assertThatThrownBy(() -> motor.referencias("{{#if x}}sem fim")).isInstanceOf(ModeloInvalidoException.class);
    }

    @Test
    void preencheFormataEscapaESaneia() {
        Map<String, Object> dados = new LinkedHashMap<>();
        CatalogoDeVariaveis.colocar(dados, "empresa.razao_social", "Clínica <b>Sol</b> & Cia");
        CatalogoDeVariaveis.colocar(dados, "contrato.valor_mensal_total", new BigDecimal("1250.00"));
        CatalogoDeVariaveis.colocar(dados, "contrato.vigencia_inicio", LocalDate.of(2027, 1, 1));
        dados.put("itens", List.of(Map.of("descricao", "Plano", "valor_mensal", new BigDecimal("10"))));

        String html = motor.renderizar("PC-1", """
                <script>alert(1)</script>
                <p onclick="x()" style="color:red">{{empresa.razao_social}}</p>
                <p>{{moeda contrato.valor_mensal_total}} ({{extenso contrato.valor_mensal_total}})</p>
                <p>Início em {{data_extenso contrato.vigencia_inicio}}</p>
                <ul>{{#each itens}}<li>{{descricao}}: {{moeda valor_mensal}}</li>{{/each}}</ul>
                """, dados);

        assertThat(html).startsWith("<!DOCTYPE html>").contains("<title>PC-1</title>");
        assertThat(html).doesNotContain("<script").doesNotContain("onclick").doesNotContain("<b>Sol");
        assertThat(html).contains("Clínica &lt;b&gt;Sol&lt;/b&gt; &amp; Cia");
        assertThat(html).contains("style=\"color:red\"");
        assertThat(html).contains("R$ 1.250,00 (mil duzentos e cinquenta reais)");
        assertThat(html).contains("1º de janeiro de 2027");
        assertThat(html).contains("<li>Plano: R$ 10,00</li>");
    }

    @Test
    void geraPdfDoModeloDeExemplo() {
        String html = motor.renderizar("Exemplo", """
                <h1>Contrato {{contrato.numero}}</h1>
                <p>{{empresa.razao_social}} — {{documento empresa.documento}}, com sede em {{empresa.endereco.completo}}.</p>
                <table><tr><th>Item</th><th class="numero">Mensal</th></tr>
                {{#each itens}}<tr><td>{{descricao}}</td><td class="numero">{{moeda valor_mensal}}</td></tr>{{/each}}</table>
                """, CatalogoDeVariaveis.exemplo());

        byte[] pdf = new PdfOpenHtml().gerar(html);

        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(pdf.length).isGreaterThan(1000);
    }
}
