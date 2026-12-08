package br.com.performacloud.platform.core.contratos.internal.adaptadores.documentos;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import org.jsoup.Jsoup;
import org.jsoup.helper.W3CDom;
import org.springframework.stereotype.Component;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

import br.com.performacloud.platform.core.contratos.internal.aplicacao.GeradorDePdf;

/**
 * PDF com OpenHTMLtoPDF (ADR-0006). O HTML já vem saneado pelo motor; aqui o jsoup só o converte em DOM, que o
 * OpenHTMLtoPDF exige bem formado. Sem URL base: o documento não busca nada na rede.
 */
@Component
class PdfOpenHtml implements GeradorDePdf {

    @Override
    public byte[] gerar(String htmlCompleto) {
        org.w3c.dom.Document dom = new W3CDom().fromJsoup(Jsoup.parse(htmlCompleto));
        try (ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.withW3cDocument(dom, null);
            builder.toStream(saida);
            builder.run();
            return saida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao gerar o PDF", e);
        }
    }
}
