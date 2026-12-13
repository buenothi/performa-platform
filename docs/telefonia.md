# Telefonia: ligar e atender pelo Service Manager

O time liga e atende pelo próprio Service Manager, no **telefone do canto da tela**. O navegador vira um ramal da
central em nuvem (PABX): ele se registra por **SIP sobre WebSocket seguro** (WebRTC), com a biblioteca
[JsSIP](https://jssip.net). Quem decide rotas, filas, URA, horário e bina é a central, como para qualquer ramal.

## Como funciona

```
Navegador (Service Manager)                         Central em nuvem (PABX)
  softphone JsSIP ── SIP sobre wss:// ───────────────►  ramal 2001 registrado
                  ◄── áudio SRTP (DTLS), opus/G.711 ──►  rotas, filas, tronco da operadora
        ▲
        │ GET /api/v1/telefonia/minha-linha (só o próprio ramal, sem cache)
  BFF ──┴── Core API, módulo telefonia (senha do ramal cifrada com PERFORMA_CHAVE_SEGREDOS)
```

- **Uma chamada por vez.** Se chegar outra durante uma ligação, o softphone responde "ocupado" (486) e a central
  segue a regra dela (fila, correio de voz, outro ramal).
- Dá para navegar entre telas durante a ligação: o telefone fica fora das rotas. Fechar a aba desliga.
- Chamada recebida abre o painel sozinha, toca um bipe e, com a aba escondida, mostra notificação do sistema (o
  navegador pede permissão no primeiro clique no telefone).
- Nos **contatos** da empresa, clicar no telefone liga pela central quando o ramal está pronto (com o prefixo
  externo da central, se houver). Sem ramal, continua sendo um link `tel:`.
- O JsSIP só é baixado por quem tem telefone (carregamento sob demanda, cerca de 50 kB comprimido).

## Configurar (Configurações > Telefonia, só administrador)

1. **Central (PABX):** endereço `wss://`, domínio SIP, prefixo para ligação externa (opcional) e servidores
   STUN/TURN (opcional). É a integração `PABX`, guardada como as outras integrações.
2. **Ramais do time:** para cada pessoa, o número do ramal, o usuário SIP (vazio usa o número), o nome na chamada e a
   senha. A senha fica cifrada (AES-256-GCM, contexto `TELEFONIA.ramal.<usuário>`) e **só vai para o navegador da
   própria pessoa**. A tela de administração nunca a devolve. O número é único no time.
3. A pessoa entra no Service Manager; o ponto verde no telefone indica ramal registrado.

Permissões: `telefonia:usar` (todos os papéis do time) usa o telefone; `configuracoes:editar` cuida da central e dos
ramais. Clientes (Smart Cloud) não têm telefone.

## O que a central precisa aceitar

| Requisito | Por quê |
|---|---|
| SIP sobre **WebSocket seguro** (`wss://`, certificado válido) | Navegador só abre WebSocket seguro numa página HTTPS |
| **DTLS-SRTP** e ICE no ramal | Todo áudio WebRTC é cifrado |
| Codec **opus** ou **G.711** (PCMU/PCMA) | Os que o navegador fala |
| Um ramal por pessoa, com usuário e senha | O softphone se registra como um ramal comum |
| TURN (recomendado) | Para quem estiver atrás de rede restritiva (hotel, 4G corporativo) |

- **Asterisk/FreePBX:** aceita. No FreePBX, ligue o WebRTC no ramal (opção "Enable WebRTC defaults") e confira o
  certificado e a porta do WebSocket seguro (8089 por padrão). No Asterisk puro, o ramal fica assim:

  ```ini
  ; http.conf: tlsenable=yes, tlsbindaddr=0.0.0.0:8089, tlscertfile/tlsprivatekey = certificado do domínio
  [transport-wss]
  type=transport
  protocol=wss
  bind=0.0.0.0

  [2001]
  type=endpoint
  context=from-agents
  disallow=all
  allow=opus,ulaw
  webrtc=yes                 ; liga DTLS-SRTP, ICE, rtcp-mux e AVPF
  dtls_auto_generate_cert=yes
  auth=2001-auth
  aors=2001
  ```

  Endereço no Service Manager: `wss://pabx.seudominio.com.br:8089/ws`.
- **3CX:** até onde se sabe, o 3CX não aceita softphone WebRTC de terceiros (tem o próprio cliente web). Confirme na
  versão de vocês; se não aceitar, use a ponte abaixo.
- **PABX de operadora:** depende do provedor. Pergunte se oferecem "ramal WebRTC" ou "SIP sobre WSS".

**Se a central não aceitar WebRTC:** um Asterisk da Performa (a imagem de `Docker - Stacks/Asterisk`) faz a ponte.
Ele recebe os ramais WebRTC do time e se registra na central do cliente como ramais SIP comuns (UDP/TLS), repassando
as chamadas nos dois sentidos.

## Testado

- Testes da Core API: `RamalTest` (regras do ramal e da central) e `TelefoniaIT` (senha cifrada que não volta na
  administração, só para o dono; número único; versão; cliente sem acesso).
- Chamada real, no navegador (Chromium com microfone simulado), contra um Asterisk 24 com WebRTC: registro do ramal,
  ligação para o eco (600), mudo, desligar, chamada recebida, atender, áudio opus nos dois sentidos.

## Modo sem Docker (API simulada)

O ramal 2001 do Thiago já existe na simulação. Para testar com uma central de verdade:

```bash
MOCK_PABX_WSS=wss://pabx.seudominio.com.br:8089/ws MOCK_PABX_DOMINIO=pabx.seudominio.com.br \
MOCK_RAMAL_SENHA='senha-do-2001' npm run dev:service-manager
```

Sem essas variáveis, a central começa desligada e dá para configurá-la na tela.

## Ainda não tem

- Histórico de chamadas na ficha da empresa (quem ligou, quando, duração) e gravação.
- Transferência e conferência pelo softphone (a central já faz por código de discagem, ex.: `*2`, `##`).
- Mais de uma chamada ao mesmo tempo.
