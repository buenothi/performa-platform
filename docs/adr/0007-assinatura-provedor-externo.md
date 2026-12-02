# ADR-0007: Assinatura eletrônica por provedor externo atrás de uma porta

- **Status:** aceito
- **Data:** 2026-12-02
- **Decisores:** Thiago

## Contexto

Contratos precisam de validade jurídica e trilha de auditoria.

## Decisão

O domínio fala com uma porta `ProvedorAssinatura`. O MVP começa com aceite simples; o primeiro adaptador externo é a Clicksign.

## Alternativas descartadas

Aceite próprio por clique como solução final; certificado ICP-Brasil próprio.

## Consequências

Validade jurídica e trilha do provedor; troca de provedor sem mexer no domínio. Custo por envelope.
