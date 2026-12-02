# ADR-0006: Templates de contrato em HTML + Handlebars, PDF com OpenHTMLtoPDF

- **Status:** aceito
- **Data:** 2026-12-02
- **Decisores:** Thiago

## Contexto

O gerador de contratos precisa de variáveis, cláusulas condicionais e pré-visualização dentro do app.

## Decisão

Templates em HTML com Handlebars (helpers `moeda`, `cnpj`, `cpf`, `data_extenso`, `extenso`), HTML sanitizado, PDF gerado com OpenHTMLtoPDF.

## Alternativas descartadas

DOCX com docx4j; templates dentro do provedor de assinatura.

## Consequências

Editor e pré-visualização no próprio app, sem depender de Word. O layout do PDF exige CSS de impressão cuidadoso.
