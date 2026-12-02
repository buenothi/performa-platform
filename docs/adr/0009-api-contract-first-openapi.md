# ADR-0009: API contract-first em OpenAPI 3.1

- **Status:** aceito
- **Data:** 2026-12-02
- **Decisores:** Thiago

## Contexto

Front e back são feitos em paralelo e por threads diferentes.

## Decisão

O contrato fica em `docs/api/openapi.yaml` (OpenAPI 3.1) e é atualizado antes do código. Erros em Problem Details (RFC 9457); concorrência otimista com `ETag`/`If-Match`. O cliente Angular será gerado a partir dele.

## Alternativas descartadas

Code-first com springdoc.

## Consequências

Front e back trabalham a partir do mesmo contrato; mudança de API aparece no review.
