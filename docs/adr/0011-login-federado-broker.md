# ADR-0011: Login federado com o Auth Server como broker

- **Status:** aceito
- **Data:** 2026-12-02
- **Decisores:** Thiago

## Contexto

Time e clientes querem entrar com contas que já têm (Entra ID, Microsoft, Google).

## Decisão

O Auth Server é o único que fala com os provedores externos e emite os tokens da plataforma. Acesso só por convite ou domínio liberado. MVP: Entra ID, Microsoft pessoal, Google e conta local; Facebook depois do MVP. Enquanto a Performa não tiver M365, o time entra com conta local e MFA (TOTP) obrigatório.

## Alternativas descartadas

Apps falando direto com cada provedor; Entra External ID ou Auth0 como IdP.

## Consequências

Uma integração por provedor, só no Auth Server. As apps não mudam quando um provedor entra ou sai.
