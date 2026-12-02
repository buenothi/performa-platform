# ADR-0003: Spring Authorization Server com issuer único e tenant como claim

- **Status:** aceito
- **Data:** 2026-12-02
- **Decisores:** Thiago

## Contexto

Requisito do projeto: autenticação por um Authorization Server feito com Spring Authorization Server. Os tenants (Performa e clientes) não têm IdP próprio no primeiro ano.

## Decisão

Um único Auth Server emite tokens para todos os tenants, com um issuer só (`https://auth.performacloud.com.br`). O tenant vai como claim: `tid`, `tenant_type` (OPERADOR ou CLIENTE) e `roles`. Cada cliente OAuth aceita só um tipo de tenant: o Service Manager só OPERADOR, o Smart Cloud só CLIENTE.

## Alternativas descartadas

Issuer por tenant; Keycloak; Cognito ou Entra External ID.

## Consequências

O código de autenticação fica com o time Java. MFA, convite e tela de login são nossos para manter.
