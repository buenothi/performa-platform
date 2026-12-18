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
| [`core-api/`](core-api/) | Monólito modular (Spring Modulith): clientes, contatos, auditoria e os próximos módulos. Postgres com RLS por tenant | 8080 |
| [`bff/`](bff/) | Spring Cloud Gateway por face: faz o login, guarda os tokens na sessão (Redis) e repassa `/api/**` | 8081 e 8082 |
| [`web/`](web/) | Workspace Angular (Angular Material com a marca Performa) com `service-manager`, `smart-cloud` e a biblioteca `shared` | 4200 e 4201 |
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

Depois de mexer no código, refaça só o que mudou: `docker compose up -d --build core-api` (ou `auth-server`,
`bff-service-manager`, `web-smart-cloud`...). O build guarda as dependências do Maven e do npm entre uma
execução e outra, então só o primeiro é demorado.

- Service Manager: http://localhost:8081 (entre com `PERFORMA_ADMIN_EMAIL` e `PERFORMA_ADMIN_PASSWORD` do `.env`)
- Smart Cloud: http://localhost:8082
- Auth Server: http://localhost:9000

O primeiro administrador da Performa é criado no primeiro start, só se ainda não existir nenhum. Usuários de
clientes ainda não têm tela de convite; até ela chegar, crie um para testar o Smart Cloud com
`./scripts/usuario-cliente-de-teste.sh <id-da-empresa> <email> <senha>` (o id está na URL da ficha da empresa).

## O que já funciona

| Face | Tela | O que faz |
|---|---|---|
| Service Manager | Empresas | Lista com busca por nome ou CNPJ/CPF e filtro por estágio |
| Service Manager | Nova empresa | Digita o CNPJ, busca os dados na Receita (BrasilAPI) e completa a ficha |
| Service Manager | Agenda | Cada pessoa conecta o Google Agenda ou o Outlook (conta pessoal ou M365) e vê a semana ([docs](docs/agenda.md)) |
| Service Manager | Financeiro | Plano de contas livre, lançamentos em partidas dobradas, faturamento dos contratos ativos com cobrança no Asaas, adimplência, despesas, NFS-e pelo Asaas (Paulistana ou Emissor Nacional), encerramento do exercício e fechamento do período, livro-caixa, balancete, balanço, DRE e fluxo de caixa ([docs](docs/financeiro.md)) |
| Service Manager | Ficha da empresa | Estágio no ciclo de vida, pendências "Antes do contrato", abas Resumo, Contatos, Faturamento, Contratos e Histórico |
| Service Manager | Editar cadastro | Inscrições, porte, origem, endereços da sede e de cobrança (o CEP traz o código IBGE) |
| Smart Cloud | Início | Progresso do cadastro e um cartão por pendência, pensado para o celular |
| Smart Cloud | Minha empresa e Contatos | O cliente completa a própria ficha e cadastra os contatos |
| Smart Cloud | Faturas | O cliente paga as faturas em aberto (boleto, Pix ou cartão) e baixa a NFS-e das pagas |

Faturamento e Contratos aparecem na ficha como abas vazias até os módulos chegarem.

## Desenvolver

Requer Java 21, Maven 3.9, Node 22 e Docker (os testes de integração usam Testcontainers).

```bash
mvn verify                       # testes unitários e de integração de todos os serviços
cd web && npm ci && npm test     # testes do Angular
```

Sem Docker, os testes de integração do Core API rodam contra um Postgres local vazio:
`TEST_PG_URL=jdbc:postgresql://localhost:5432/core_test mvn -pl core-api verify` (usuário `TEST_PG_USER`,
padrão `postgres`, e senha `TEST_PG_PASSWORD`).

Para rodar um serviço fora do Docker, suba só a infraestrutura (`docker compose up postgres redis` em
`deploy/`) e rode `mvn -pl <serviço> spring-boot:run`, passando as senhas do `.env` como variáveis de
ambiente (`AUTH_DB_PASSWORD`, `CORE_DB_OWNER_PASSWORD`, `CORE_DB_APP_PASSWORD` e os segredos dos clientes).
As variáveis aceitas estão no `application.yml` de cada serviço, com padrões para `localhost`.

## Produção

VPS única (Hostinger) com o mesmo Compose, `deploy/producao.yml` por cima, Cloudflare Tunnel na frente e backup
diário do Postgres para fora da VPS: passo a passo em [docs/producao-vps.md](docs/producao-vps.md).

## Regras do repositório

- Toda mudança de API começa em [`docs/api/openapi.yaml`](docs/api/openapi.yaml) (ADR-0009).
- Decisão de arquitetura nova ou revista vira ADR em [`docs/adr/`](docs/adr/).
- Dentro de cada módulo da Core API: domínio puro, aplicação e adaptadores, verificados no build (ADR-0012).
- Toda tabela de negócio tem `tenant_id` e política de RLS, com teste de isolamento (ADR-0005).
- Segredos só por variável de ambiente; nada de senha ou chave no repositório.
