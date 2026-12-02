# ADR-0001: Monólito modular com Spring Modulith para a Core API

- **Status:** aceito
- **Data:** 2026-12-02
- **Decisores:** Thiago

## Contexto

O time é pequeno e o domínio (clientes, contatos, faturamento, contratos, provisionamento) ainda está sendo descoberto. Microsserviços trariam deploys, bancos e contratos de rede a mais antes de existirem motivos para separar.

## Decisão

A Core API é um único processo Spring Boot organizado em módulos do Spring Modulith (um pacote por contexto, `internal/` fechado). As fronteiras são verificadas por teste (`ModularidadeTest`) no build.

## Alternativas descartadas

Microsserviços por contexto desde o início.

## Consequências

Um deploy e um banco para operar. Um módulo pode ser extraído depois sem reescrever o domínio, porque a comunicação entre módulos já é por eventos e APIs públicas do módulo.
