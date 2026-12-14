# Agenda (Service Manager)

Item **Agenda** no menu do Service Manager, para todo o time (`agenda:usar`). Cada pessoa conecta a **própria**
agenda do Google ou do Outlook e vê a semana com os compromissos num lugar só. Ninguém vê a agenda de outra pessoa.
O desenho está no [ADR-0013](adr/0013-agenda-oauth-por-pessoa.md).

## Como funciona

1. O administrador cria um app OAuth em cada provedor (passo a passo abaixo) e liga em
   **Configurações > Integrações** (`GOOGLE_AGENDA` e `MICROSOFT_AGENDA`). Precisa de `PERFORMA_CHAVE_SEGREDOS`.
2. A pessoa abre **Agenda** e clica em **Conectar**. O navegador vai ao Google ou à Microsoft, ela autoriza e volta
   para `/agenda`.
3. A Core API guarda o refresh token cifrado (AES-256-GCM, contexto amarrado à conexão) e renova o access token
   sozinha. Se a pessoa tirar o acesso pela conta dela, a tela pede **Conectar de novo**.

Fluxo: código de autorização com PKCE (S256) e `state` de uso único, válido por 10 minutos e preso à pessoa e ao
provedor. A volta (`/api/v1/agenda/retorno/{google|microsoft}`) passa pelo BFF, que já tem a sessão da pessoa, e
termina num redirecionamento para `/agenda?conexao=ok` ou `/agenda?conexao=erro&motivo=...`.

O que se lê: a agenda principal, com eventos recorrentes já expandidos, no máximo 93 dias por consulta. Os escopos
já incluem escrita (`calendar.events` no Google, `Calendars.ReadWrite` na Microsoft) para os follow-ups do funil de
vendas entrarem na agenda depois sem pedir a conexão de novo. Hoje nada é escrito.

## Endereço de retorno

`<SERVICE_MANAGER_URL>/api/v1/agenda/retorno/google` e `.../retorno/microsoft`. Em produção:
`https://manager.performacloud.com.br/api/v1/agenda/retorno/google`. Localmente: `http://localhost:8081/...`.
A Core API lê `SERVICE_MANAGER_URL` (no Compose, vem de `SERVICE_MANAGER_PUBLIC_URL` do `.env`; padrão `http://localhost:8081`). A tela de Agenda mostra o endereço exato ao
administrador enquanto a integração estiver desligada.

## Criar o app no Google

1. [Google Cloud Console](https://console.cloud.google.com/) > novo projeto (ex.: "Performa Service Manager").
2. **APIs e serviços > Biblioteca**: ative a **Google Calendar API**.
3. **Tela de consentimento OAuth**: tipo **Externo**, escopos `openid`, `email` e `.../auth/calendar.events`.
   Enquanto o app estiver em "Teste", só os e-mails cadastrados como usuários de teste conseguem conectar (até 100),
   e o Google derruba o acesso a cada 7 dias. Para uso contínuo, publique o app: `calendar.events` é um escopo
   sensível e passa por verificação do Google.
4. **Credenciais > Criar credenciais > ID do cliente OAuth**, tipo **Aplicativo da Web**, com o endereço de retorno
   acima em "URIs de redirecionamento autorizados".
5. Copie o ID e a chave secreta para Configurações > Integrações > Google Agenda e ligue.

## Criar o app na Microsoft (aceita conta pessoal)

1. [Portal do Entra](https://entra.microsoft.com/) > **Registros de aplicativo > Novo registro**. Dá para criar com
   uma conta pessoal (Outlook.com), sem M365.
2. Tipos de conta: **Contas em qualquer diretório organizacional e contas Microsoft pessoais**. Assim entram tanto
   Outlook.com/Hotmail quanto qualquer Microsoft 365.
3. URI de redirecionamento: plataforma **Web**, com o endereço de retorno acima.
4. **Permissões de API > Microsoft Graph > Delegadas**: `User.Read`, `Calendars.ReadWrite`, `offline_access`.
5. **Certificados e segredos > Novo segredo do cliente**. Anote quando vence: vencido, ninguém renova o acesso até
   trocar o segredo em Configurações.
6. Em Configurações > Integrações > Outlook, preencha o ID do aplicativo e o segredo. Deixe **Locatário** vazio
   (`common`). Quando a Performa tiver o próprio M365, ponha o ID do locatário para aceitar só contas dele.

## Outros provedores

Cada provedor é um adaptador da porta `ClienteDeAgenda` (`agenda.internal.aplicacao`): URL de autorização, troca
do código, renovação, conta e eventos. Para CalDAV (iCloud, Zoho, Nextcloud), o adaptador usaria usuário e senha de
app no lugar do OAuth; a porta e a tela continuam as mesmas, mas a conexão precisaria de um formulário em vez do
redirecionamento.

## Para outros módulos

API pública `agenda.Agendas#eventos(usuarioId, de, ate)`, que devolve `EventoDeAgenda`. O funil de vendas pode usar
para mostrar a agenda de quem é responsável pelo lead. Criar evento (follow-up) é o próximo passo e entra na mesma
porta.
