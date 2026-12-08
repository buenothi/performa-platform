package br.com.performacloud.platform.core.contratos.internal.adaptadores.documentos;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Entities;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

import com.github.jknack.handlebars.Context;
import com.github.jknack.handlebars.Handlebars;
import com.github.jknack.handlebars.HandlebarsException;
import com.github.jknack.handlebars.Helper;
import com.github.jknack.handlebars.TagType;
import com.github.jknack.handlebars.Template;
import com.github.jknack.handlebars.context.MapValueResolver;

import br.com.performacloud.platform.core.contratos.internal.aplicacao.MotorDeModelos;
import br.com.performacloud.platform.core.contratos.internal.dominio.Formatos;
import br.com.performacloud.platform.core.contratos.internal.dominio.ModeloInvalidoException;
import br.com.performacloud.platform.core.contratos.internal.dominio.PorExtenso;

/**
 * Motor de modelos com Handlebars.java (ADR-0006). Valores são escapados pelo Handlebars; o HTML resultante passa
 * pelo jsoup, que remove script, iframe, eventos e o que mais não for texto de documento.
 */
@Component
class MotorHandlebars implements MotorDeModelos {

    /** Helpers deste motor e os blocos nativos do Handlebars que os modelos podem usar. */
    static final Set<String> HELPERS = Set.of("moeda", "documento", "cnpj", "cpf", "cep", "data", "data_extenso",
            "extenso", "numero_extenso", "if", "unless", "each", "with");

    private static final Safelist PERMITIDO = Safelist.relaxed()
            .addTags("hr", "span", "div", "section", "header", "footer", "article", "small", "s")
            .addAttributes(":all", "style", "class")
            .addAttributes("td", "colspan", "rowspan", "align")
            .addAttributes("th", "colspan", "rowspan", "align")
            // Sem imagens: o PDF não busca nada fora do documento.
            .removeTags("img");

    private static final String CSS = """
            @page { size: A4; margin: 22mm 20mm 24mm 20mm;
                    @bottom-center { content: "Página " counter(page) " de " counter(pages); font-size: 8.5pt; color: #555; } }
            html { background: #fff; }
            body { font-family: Helvetica, Arial, sans-serif; font-size: 10.5pt; line-height: 1.5; color: #1a1a1a; margin: 0; }
            main.documento { max-width: 170mm; margin: 0 auto; }
            @media screen { body { padding: 16px; } }
            h1 { font-size: 15pt; text-align: center; margin: 0 0 12pt; }
            h2 { font-size: 12pt; margin: 16pt 0 6pt; }
            h3 { font-size: 11pt; margin: 12pt 0 4pt; }
            p { margin: 0 0 8pt; text-align: justify; }
            table { width: 100%; border-collapse: collapse; margin: 6pt 0 10pt; }
            th, td { border: 1px solid #9a9a9a; padding: 4pt 6pt; vertical-align: top; }
            th { background: #eef1f4; text-align: left; }
            td.numero, th.numero { text-align: right; white-space: nowrap; }
            .assinaturas { margin-top: 36pt; }
            .assinatura { display: inline-block; width: 45%; margin-right: 4%; text-align: center; border-top: 1px solid #333; padding-top: 4pt; margin-top: 40pt; }
            .quebra { page-break-before: always; }
            """;

    private final Handlebars handlebars;

    MotorHandlebars() {
        handlebars = new Handlebars();
        handlebars.registerHelper("moeda", (Helper<Object>) (v, o) -> Formatos.moeda(Formatos.valor(v)));
        Helper<Object> documento = (v, o) -> v == null ? "" : Formatos.documento(v.toString());
        handlebars.registerHelper("documento", documento);
        handlebars.registerHelper("cnpj", documento);
        handlebars.registerHelper("cpf", documento);
        handlebars.registerHelper("cep", (Helper<Object>) (v, o) -> v == null ? "" : Formatos.cep(v.toString()));
        handlebars.registerHelper("data", (Helper<Object>) (v, o) -> Formatos.data(Formatos.dataDe(v)));
        handlebars.registerHelper("data_extenso",
                (Helper<Object>) (v, o) -> Formatos.dataPorExtenso(Formatos.dataDe(v)));
        handlebars.registerHelper("extenso", (Helper<Object>) (v, o) -> {
            var valor = Formatos.valor(v);
            return valor == null ? "" : PorExtenso.reais(valor);
        });
        handlebars.registerHelper("numero_extenso", (Helper<Object>) (v, o) -> {
            var valor = Formatos.valor(v);
            return valor == null ? "" : PorExtenso.numero(valor.longValue());
        });
    }

    @Override
    public Set<String> referencias(String corpo) {
        if (corpo == null) {
            return Set.of();
        }
        if (corpo.contains("{{>") || corpo.contains("{{~>")) {
            throw new ModeloInvalidoException(List.of("Modelos não podem incluir outros modelos ({{> ...}})"));
        }
        Template t = compilar(corpo);
        if (!t.collect(TagType.TRIPLE_VAR, TagType.AMP_VAR).isEmpty()) {
            throw new ModeloInvalidoException(List.of(
                    "Use {{ }} (duas chaves): HTML vindo de variável não é aceito no documento"));
        }
        Set<String> refs = new LinkedHashSet<>();
        for (String nome : t.collect(TagType.VAR, TagType.SECTION, TagType.SUB_EXPRESSION)) {
            if (!HELPERS.contains(nome)) {
                refs.add(nome);
            }
        }
        for (String p : t.collectReferenceParameters()) {
            refs.add(p);
        }
        return refs;
    }

    @Override
    public String renderizar(String titulo, String corpo, Map<String, Object> dados) {
        referencias(corpo);
        String preenchido;
        try {
            preenchido = compilar(corpo).apply(Context.newBuilder(dados).resolver(MapValueResolver.INSTANCE).build());
        } catch (HandlebarsException | IOException e) {
            throw new ModeloInvalidoException(List.of("Não foi possível preencher o modelo: " + primeiraLinha(e)));
        }
        Document.OutputSettings saida = new Document.OutputSettings().prettyPrint(false);
        String limpo = Jsoup.clean(preenchido, "", PERMITIDO, saida);
        return "<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"/><title>"
                + Entities.escape(titulo == null ? "Documento" : titulo) + "</title><style>" + CSS
                + "</style></head><body><main class=\"documento\">" + limpo + "</main></body></html>";
    }

    private Template compilar(String corpo) {
        try {
            return handlebars.compileInline(corpo);
        } catch (HandlebarsException | IOException e) {
            throw new ModeloInvalidoException(List.of("Erro de sintaxe no modelo: " + primeiraLinha(e)));
        }
    }

    private static String primeiraLinha(Exception e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        int quebra = m.indexOf('\n');
        return quebra < 0 ? m : m.substring(0, quebra);
    }
}
