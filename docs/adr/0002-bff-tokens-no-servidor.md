# ADR-0002: BFF com tokens no servidor e cookie HttpOnly no navegador

- **Status:** aceito
- **Data:** 2026-12-02
- **Decisores:** Thiago

## Contexto

As duas faces são SPAs Angular. Guardar access e refresh tokens no navegador os expõe a qualquer XSS.

## Decisão

Cada face tem um BFF (Spring Cloud Gateway server webmvc) que faz o login OAuth2 como cliente confidencial, guarda os tokens na sessão (Redis) e repassa `/api/**` à Core API com `TokenRelay`. O navegador só tem o cookie `PERFORMA_SESSION` (HttpOnly, SameSite=Lax) e o `XSRF-TOKEN` para CSRF.

## Alternativas descartadas

SPA como cliente público com PKCE e tokens no browser.

## Consequências

Nenhum token exposto a XSS. Exige Redis para a sessão e proteção CSRF em toda escrita. Chamadas de API sem sessão recebem 401 e o SPA leva ao login; o logout devolve 202 com o end-session do Auth Server.
