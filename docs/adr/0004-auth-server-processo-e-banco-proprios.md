# ADR-0004: Auth Server em processo e banco próprios

- **Status:** aceito
- **Data:** 2026-12-02
- **Decisores:** Thiago

## Contexto

Credenciais e sessões de autorização são o dado mais sensível da plataforma.

## Decisão

O Auth Server roda em processo separado com banco próprio (`performa_auth`), schema `identidade` mais as tabelas do Spring Authorization Server.

## Alternativas descartadas

Auth embutido na Core API.

## Consequências

Credenciais isoladas do dado de negócio. O Auth Server pode servir a futuros produtos da Performa.
