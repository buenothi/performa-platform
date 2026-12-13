# ADR-0013: Agenda conectada por pessoa, com OAuth na Core API e provedor atrás de uma porta

- **Status:** proposto
- **Data:** 2026-12-13
- **Decisores:** Thiago

## Contexto

O time quer ver os compromissos no Service Manager e, depois, criar follow-ups do funil de vendas na agenda. A
Performa ainda não tem Microsoft 365: cada pessoa usa Google ou Outlook pessoal. O login no Service Manager é do
Auth Server (ADR-0003, ADR-0011), e o navegador só fala com o BFF (ADR-0002).

## Decisão

- Cada pessoa conecta a **própria** agenda por OAuth 2.0 (código de autorização + PKCE). Não há conta de serviço nem
  delegação de domínio: funciona com conta pessoal e com qualquer M365 (`common` na Microsoft).
- A **Core API** é o cliente OAuth do provedor (módulo `agenda`), não o BFF nem o Auth Server. Os tokens de agenda
  são dados de negócio, ficam no Postgres cifrados com a chave da plataforma (`configuracoes.Segredos`) e servem a
  jobs e a outros módulos (funil), o que a sessão do BFF não permitiria.
- A volta do OAuth passa pelo BFF (`/api/**`), que já tem a sessão da pessoa; a Core API confere que o `state` é
  dela e redireciona para a tela.
- As credenciais do app OAuth ficam em Configurações > Integrações (`GOOGLE_AGENDA`, `MICROSOFT_AGENDA`), como as
  demais integrações.
- Cada provedor é um adaptador da porta `ClienteDeAgenda`. Google Calendar e Microsoft Graph hoje; CalDAV depois.

## Alternativas descartadas

- Reaproveitar o login federado do Auth Server (ADR-0011) para pegar o acesso à agenda: misturaria a identidade de
  quem entra com a agenda que a pessoa quer ver (que pode ser outra conta) e exigiria repassar tokens do Auth Server
  para a Core API.
- Assinatura de agenda por link iCal: só leitura, atraso de horas e link secreto que vaza fácil.
- Biblioteca de agregação paga (Nylas, Cronofy): custo por conta e dados de agenda passando por terceiro.

## Consequências

- Um app OAuth por provedor para manter (segredo da Microsoft vence; o Google exige verificação para sair do modo
  de teste com `calendar.events`).
- Os escopos já pedem escrita, para o funil não precisar de nova conexão.
- Isolamento por pessoa é feito pela aplicação (`usuario_id` = `sub` do token); o RLS garante só que é o time
  Performa (tenant operador).
