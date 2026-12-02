# ADR-0008: Eventos de domínio com o outbox do Spring Modulith; Kafka adiado

- **Status:** aceito
- **Data:** 2026-12-02
- **Decisores:** Thiago

## Contexto

Módulos precisam reagir uns aos outros (auditoria, provisionamento) com entrega garantida.

## Decisão

Eventos publicados pelo `ApplicationEventPublisher` e persistidos no registro de publicações do Spring Modulith (`event_publication`, JDBC). Ouvintes usam `@ApplicationModuleListener`.

## Alternativas descartadas

Kafka ou RabbitMQ desde o início.

## Consequências

Entrega garantida sem infraestrutura extra. Quando surgir consumidor externo, os eventos são externalizados sem mudar o contrato.
