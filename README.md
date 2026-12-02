# Performa Platform

Plataforma da Performa Cloud com duas faces sobre o mesmo backend:

- **Performa Service Manager**: usado pelo time Performa para cadastrar clientes, contatos, faturamento e contratos.
- **Performa Smart Cloud**: usado pelos clientes para completar o cadastro, ver e assinar contratos.

O desenho completo (domínio, arquitetura, Authorization Server, modelo de dados, estados do contrato, API,
UX e ADRs) está no [documento de projeto](https://claude.ai/artifact/U7kXLdQ5qxvGrp8JP1CEn2) e em [`docs/`](docs/).

## Como está organizado

| Pasta | O que é | Porta local |
|---|---|---|
| [`auth-server/`](auth-server/) | Spring Authorization Server: login, clientes OAuth, tokens com `tid`, `tenant_type` e `roles` | 9000 |
| [`core-api/`](core-api/) | Monólito modular (Spring Modulith): clientes, auditoria e os próximos módulos. Postgres com RLS por tenant | 8080 |
| [`bff/`](bff/) | Spring Cloud Gateway por face: faz o login, guarda os tokens na sessão (Redis) e repassa `/api/**` | 8081 e 8082 |
| [`web/`](web/) | Workspace Angular com `service-manager`, `smart-cloud` e a biblioteca `shared` | 4200 e 4201 |
| [`docs/`](docs/) | ADRs e o contrato OpenAPI (contract-first) | |
| [`deploy/`](deploy/) | Docker Compose do ambiente completo | |

```mermaid
flowchart LR
  nav[Navegador] -->|cookie de sessão| sm[BFF Service Manager :8081]
  nav -->|cookie de sessão| sc[BFF Smart Cloud :8082]
  nav -->|login| as[Auth Server :9000]
  sm & sc -->|Bearer| api[Core API :8080]
  sm & sc --> web[Angular]
  sm & sc --- redis[(Redis)]
  as --- pga[(performa_auth)]
  api --- pgc[(performa_core + RLS)]
```

## Subir tudo com Docker

Requer Docker com Compose v2.

```bash
cd deploy
cp .env.example .env        # troque as senhas
docker compose up --build
```

- Service Manager: http://localhost:8081 (entre com `PERFORMA_ADMIN_EMAIL` e `PERFORMA_ADMIN_PASSWORD` do `.env`)
- Smart Cloud: http://localhost:8082
- Auth Server: http://localhost:9000

O primeiro administrador da Performa é criado no primeiro start, só se ainda não existir nenhum. Usuários de
clientes ainda não têm tela de convite; isso vem no próximo módulo.

## Desenvolver

Requer Java 21, Maven 3.9, Node 22 e Docker (os testes de integração usam Testcontainers).

```bash
mvn verify                       # testes unitários e de integração de todos os serviços
cd web && npm ci && npm test     # testes do Angular
```

Para rodar um serviço fora do Docker, suba só a infraestrutura (`docker compose up postgres redis` em
`deploy/`) e rode `mvn -pl <serviço> spring-boot:run`, passando as senhas do `.env` como variáveis de
ambiente (`AUTH_DB_PASSWORD`, `CORE_DB_OWNER_PASSWORD`, `CORE_DB_APP_PASSWORD` e os segredos dos clientes).
As variáveis aceitas estão no `application.yml` de cada serviço, com padrões para `localhost`.

## Regras do repositório

- Toda mudança de API começa em [`docs/api/openapi.yaml`](docs/api/openapi.yaml) (ADR-0009).
- Decisão de arquitetura nova ou revista vira ADR em [`docs/adr/`](docs/adr/).
- Toda tabela de negócio tem `tenant_id` e política de RLS, com teste de isolamento (ADR-0005).
- Segredos só por variável de ambiente; nada de senha ou chave no repositório.
