# ADR-0005: Multi-tenancy com schema compartilhado, tenant_id e Row Level Security

- **Status:** aceito
- **Data:** 2026-12-02
- **Decisores:** Thiago

## Contexto

Dezenas de clientes no horizonte próximo, cada um com poucos dados. Um bug de filtro não pode vazar dado entre clientes.

## Decisão

Todas as tabelas de negócio têm `tenant_id`. O Postgres aplica Row Level Security (FORCE) com políticas que leem `app.tenant_id` e `app.tenant_type`, definidos em toda conexão pelo `TenantAwareDataSource`. A aplicação conecta com o papel `performa_app`, que não é dono das tabelas; o Flyway roda com o dono.

## Alternativas descartadas

Schema por tenant; banco por tenant.

## Consequências

Simples de operar, migração única. O RLS é a rede de segurança contra filtro esquecido. Operadores (OPERADOR) enxergam todos os tenants por política explícita.
