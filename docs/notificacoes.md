# Alertas e lembretes (Service Manager)

Módulo `notificacoes` da Core API. Avisa o **time Performa** pelo Slack, pelo Microsoft Teams ou pelo WhatsApp
(oficial da Meta ou Evolution). Mensagem para o cliente ainda não sai daqui: precisa de opt-in do contato e de
modelo aprovado na Meta, e entra num passo seguinte.

## Onde se configura

- **Configurações > Integrações:** credenciais de cada canal (só o administrador).
- **Configurações > Alertas:** liga cada tipo de alerta, escolhe os destinos, manda um teste e mostra os últimos
  envios, com o erro de cada falha e o botão **Reenviar**.
- **Ficha da empresa > Lembretes:** qualquer pessoa do time agenda "me lembre disso em tal dia e hora". O
  navegador guarda o último canal e número usados.

## Alertas

| Alerta | Quando sai |
| --- | --- |
| Contrato enviado ao cliente | Na hora em que o contrato vai para aceite |
| Cliente aceitou o contrato | Na hora do aceite no Smart Cloud |
| Cliente pediu ajustes | Quando o cliente devolve o contrato (volta para rascunho) |
| Contrato entrou em vigor | Na ativação (manual ou pelo job das 00:10) |
| Empresa suspensa ou encerrada | Na mudança de estágio, com o motivo |
| Aceite atrasado | Às 8h, contrato aguardando aceite há N dias ou mais (padrão 3). Uma vez por envio |
| Empresa parada | Às 8h, empresa no ciclo sem alteração há N dias ou mais (padrão 14). Uma vez por parada |
| Resumo do dia | Às 8h: empresas no ciclo com o cliente e com o time, paradas e contratos aguardando aceite |

Os alertas de evento escutam `StatusDoContratoAlterado` e `EstagioDaEmpresaAlterado` depois do commit. Os
diários leem `contratos.Contratos#aguardandoAceite` e `painel.PainelDoTime#empresasNoCiclo` (a mesma regra do
painel). Horários em America/Sao_Paulo; o cron diário é `performa.notificacoes.diario-cron`.

## Fila de envios

Todo alerta e lembrete vira uma linha em `notificacoes.envio`, uma por destino. A chave (id do evento, ou
"empresa + data da última alteração") impede mandar o mesmo alerta duas vezes ao mesmo destino. Um job a cada
30 s entrega o que está na fila. Falha temporária (5xx, 408, 429, sem resposta) tenta de novo em 1 min, 5 min,
30 min e 2 h; na quinta tentativa, ou numa falha definitiva (4xx, integração desligada, modelo da Meta não
configurado), fica **Falhou** até alguém reenviar. O histórico fica 90 dias.

## Configurar cada canal

**Slack.** Em api.slack.com/apps, crie um app no workspace, ligue **Incoming Webhooks** e use **Add New Webhook
to Workspace** escolhendo o canal. Cole a URL `https://hooks.slack.com/services/...` em Integrações > Slack.

**Microsoft Teams.** Os conectores do Office 365 (o "Incoming Webhook" antigo) foram aposentados; o caminho atual é
o app **Workflows**: no canal, **Workflows > Enviar alertas de webhook para um canal** (*Post to a channel when a
webhook request is received*), e copie a URL gerada. Precisa de Microsoft 365, que a Performa ainda não tem: o
canal fica pronto para quando tiver. A mensagem vai como Adaptive Card com o botão "Abrir no Service Manager".

**WhatsApp oficial (Meta).** Fora da janela de 24 h desde a última mensagem da pessoa, a Meta só aceita
**modelo aprovado**. Crie no WhatsApp Manager um modelo da categoria **Utilidade**, em português, com duas
variáveis no corpo, por exemplo:

```
Performa: {{1}}
{{2}}
```

Depois de aprovado, informe o nome em Integrações > WhatsApp oficial > **Modelo de mensagem dos alertas** (e o
idioma, se não for `pt_BR`). A versão da Graph API é `performa.notificacoes.meta-url`
(padrão `https://graph.facebook.com/v25.0`). Cada mensagem de modelo é cobrada pela Meta.

**Evolution.** Usa `url_base`, a **instância padrão** e a API key global de Integrações > Evolution
(`POST {url_base}/message/sendText/{instancia}`). O destino pode ser um número ou um grupo (`...@g.us`). Texto
livre, sem modelo.

## Variáveis

- `SERVICE_MANAGER_PUBLIC_URL` no `deploy/.env` (vira `SERVICE_MANAGER_URL` da Core API): endereço dos links nas
  mensagens. Padrão `http://localhost:8081`; em produção, `https://manager.performacloud.com.br`.
- `performa.notificacoes.agendamento=false` desliga a fila e o job diário (os testes usam).

## Permissões

`configuracoes:ler`/`configuracoes:editar` (administrador) para Alertas; `lembretes:usar` (todo o time) para
lembretes e para a lista de canais.

## Ainda não tem

- Mensagem para o cliente (lembrete de aceite, de cadastro incompleto), com opt-in por contato.
- Destino por pessoa do time ("o responsável pela empresa"): espera `responsavel_performa_id`.
- E-mail como canal.
