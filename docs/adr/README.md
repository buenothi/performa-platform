# Decisões de arquitetura

Cada decisão relevante vira um ADR neste diretório, numerado em sequência. Um ADR aceito não é
editado: se a decisão mudar, escreva um novo ADR que o substitui e marque o antigo como
**substituído por ADR-NNNN**.

| ADR | Decisão | Status |
|---|---|---|
| [0001](0001-monolito-modular-spring-modulith.md) | Monólito modular com Spring Modulith para a Core API | aceito |
| [0002](0002-bff-tokens-no-servidor.md) | BFF com tokens no servidor e cookie HttpOnly no navegador | aceito |
| [0003](0003-spring-authorization-server-issuer-unico.md) | Spring Authorization Server com issuer único e tenant como claim | aceito |
| [0004](0004-auth-server-processo-e-banco-proprios.md) | Auth Server em processo e banco próprios | aceito |
| [0005](0005-multitenancy-rls.md) | Multi-tenancy com schema compartilhado, tenant_id e Row Level Security | aceito |
| [0006](0006-templates-html-handlebars-pdf.md) | Templates de contrato em HTML + Handlebars, PDF com OpenHTMLtoPDF | aceito |
| [0007](0007-assinatura-provedor-externo.md) | Assinatura eletrônica por provedor externo atrás de uma porta | aceito |
| [0008](0008-eventos-outbox-modulith.md) | Eventos de domínio com o outbox do Spring Modulith; Kafka adiado | aceito |
| [0009](0009-api-contract-first-openapi.md) | API contract-first em OpenAPI 3.1 | aceito |
| [0010](0010-provisionamento-consumidor-de-contrato.md) | Provisionamento como módulo consumidor de ContratoAtivado | aceito |
| [0011](0011-login-federado-broker.md) | Login federado com o Auth Server como broker | aceito |
| [0012](0012-hexagonal-dentro-dos-modulos.md) | Arquitetura hexagonal dentro de cada módulo da Core API | aceito |
| [0013](0013-agenda-oauth-por-pessoa.md) | Agenda conectada por pessoa, com OAuth na Core API e provedor atrás de uma porta | proposto |

## Modelo

```markdown
# ADR-NNNN: título

- **Status:** proposto | aceito | substituído por ADR-NNNN
- **Data:** AAAA-MM-DD
- **Decisores:**

## Contexto
## Decisão
## Alternativas descartadas
## Consequências
```
