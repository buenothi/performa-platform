# ADR-0012: Arquitetura hexagonal dentro de cada módulo da Core API

- **Status:** aceito
- **Data:** 2026-12-07
- **Decisores:** Thiago

## Contexto

O ADR-0001 separou a Core API em módulos do Spring Modulith, mas dentro de cada módulo as entidades JPA eram
também o modelo de domínio. As regras de negócio dependiam do Hibernate e só eram testáveis com Spring e banco.
O módulo de contratos (estados, aditivos, gerador) vai concentrar a maior parte das regras do produto.

## Decisão

Cada módulo de negócio da Core API segue portas e adaptadores dentro de `internal/`:

| Pacote | O que tem | Pode depender de |
|---|---|---|
| `internal.dominio` | Agregados, value objects, exceções e as portas de saída (repositórios) | Só Java e `shared` |
| `internal.aplicacao` | Casos de uso (serviços) e portas para serviços externos | Domínio; Spring só para transação e eventos |
| `internal.adaptadores.web` | Controllers, formatos JSON, Problem Details | Aplicação e domínio |
| `internal.adaptadores.persistencia` | Entidades JPA, Spring Data e a implementação das portas | Domínio |
| `internal.adaptadores.<outro>` | Clientes HTTP de terceiros e afins | Aplicação e domínio |

As regras são verificadas no build pelo `ArquiteturaHexagonalTest` (ArchUnit), ao lado do `ModularidadeTest`, que
continua cuidando das fronteiras entre módulos. O BFF e o Auth Server ficam fora: são quase só configuração.

Concessão pragmática: a aplicação usa `@Transactional` e `ApplicationEventPublisher`, porque o outbox do Spring
Modulith (ADR-0008) depende da transação do Spring. Abstrair isso atrás de portas não traria ganho real.

## Alternativas descartadas

- Manter a entidade JPA como domínio: menos código, mas regras presas ao Hibernate e testes sempre com banco.
- Hexagonal com módulos Maven separados por camada: isolamento pelo compilador, mas muito mais estrutura para um
  time pequeno. O teste de arquitetura dá a mesma garantia com menos cerimônia.

## Consequências

- O domínio é testado em milissegundos, sem Spring (`EmpresaTest`, `ContatoTest`).
- Há mapeamento entre o domínio e a entidade JPA em cada módulo, e mais classes por módulo.
- A concorrência otimista vira `VersaoDesatualizadaException` (em `shared`); o adaptador de persistência traduz a
  exceção do JPA para ela.
