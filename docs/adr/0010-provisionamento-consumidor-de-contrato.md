# ADR-0010: Provisionamento como módulo consumidor de ContratoAtivado

- **Status:** aceito
- **Data:** 2026-12-02
- **Decisores:** Thiago

## Contexto

Ativar um contrato dispara a criação das stacks do cliente (n8n, WhatsApp, Chatwoot, telefonia).

## Decisão

O provisionamento é um módulo que consome `ContratoAtivado`, com parâmetros validados pelo JSON Schema do produto e segredos em cofre (SOPS ou Secrets Manager).

## Alternativas descartadas

Provisionar direto no fluxo do contrato.

## Consequências

O contrato não falha por erro de infraestrutura. A execução é idempotente e pode ser repetida. O núcleo não conhece Docker.
