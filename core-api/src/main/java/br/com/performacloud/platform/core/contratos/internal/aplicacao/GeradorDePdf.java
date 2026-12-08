package br.com.performacloud.platform.core.contratos.internal.aplicacao;

/** Porta para transformar o HTML renderizado em PDF (OpenHTMLtoPDF, ADR-0006). */
public interface GeradorDePdf {

    byte[] gerar(String htmlCompleto);
}
