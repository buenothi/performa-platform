# Captura de leads pelas redes sociais

Página pública do Smart Cloud que transforma quem clica num link da bio, num post ou num anúncio em lead no funil
do Service Manager, pedindo o mínimo: **nome, WhatsApp e e-mail (opcional)**.

## Caminho do lead

1. A pessoa abre `https://smartcloud.performacloud.com.br/conhecer?utm_source=instagram&utm_medium=bio&utm_campaign=...`.
   A página abre sem login e sem a moldura do portal.
2. Ao enviar, o navegador chama `POST /api/v1/publico/leads` (BFF do Smart Cloud → Core API, sem token).
3. A Core API (`vendas.CapturaDeLeads`) cria o lead em **Novo**:
   - **canal** pelo `utm_source` (instagram, facebook/fb, linkedin, whatsapp, google; sem source = Site; outro = Outro);
   - **campanha** pelo `utm_campaign`; os quatro UTMs ficam guardados (`vendas.lead.utm_*`) e aparecem na ficha;
   - **responsável** pelo rodízio (Vendas › Captura): a vez é de quem recebeu há mais tempo ou nunca recebeu;
   - quem já tem lead **em aberto** com o mesmo WhatsApp ou e-mail não ganha outro lead: a volta vira nota na
     linha do tempo.
4. Publica `LeadRecebido`; o módulo Notificações manda o alerta **Lead novo pela captura** (`LEAD_RECEBIDO`,
   ligar em Configurações › Alertas) pelo Slack, Teams ou WhatsApp, com o link da ficha.

## Proteções do formulário público

- **Limite de envios** em memória: 5 por IP a cada 10 minutos e 60 por minuto no total (`429` com `Retry-After`).
  Ajustes: `performa.vendas.captura.limite-por-ip`, `.janela` e `.limite-geral-por-minuto`.
- **IP de quem enviou:** o BFF usa o `CF-Connecting-IP` do Cloudflare Tunnel (ou o endereço da conexão) e manda
  em `X-Performa-Ip-Cliente`, trocando o que vier do navegador. Cookie e Authorization não seguem para a Core API.
- **Campo isca** `website`, escondido: preenchido, a resposta é a mesma de um envio certo e nada é gravado.
- Captcha (Cloudflare Turnstile) fica para quando aparecer abuso que passe por essas duas barreiras.

## Configuração

- `BFF_CAPTURA_PUBLICA=true` só no `bff-smart-cloud` (já no `deploy/docker-compose.yml`). Libera sem login
  `GET /conhecer`, os arquivos do app (`/*.js`, `/*.css`, imagens) e `POST /api/v1/publico/**`.
- Os links com UTM saem prontos em **Vendas › Captura** (Instagram bio/anúncio/stories, Facebook, LinkedIn,
  WhatsApp, Google), com campanha e criativo.
- Sem Docker: `npm run dev:smart-cloud` e abrir `http://localhost:4201/conhecer`; o lead aparece no funil de
  `npm run dev:service-manager` (mesma API simulada).

## Fase 2

Webhook do Meta Lead Ads (formulário dentro do Instagram/Facebook) e do LinkedIn Lead Gen Forms, chamando a mesma
porta `CapturaDeLeads` com `idExterno`. Ganham rodízio, UTM e alerta sem mudança.
