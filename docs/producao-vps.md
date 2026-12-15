# Produção numa VPS (Hostinger)

Os dois portais, o Auth Server, a Core API, o Postgres e o Redis rodam juntos numa VPS só, pelo mesmo
`deploy/docker-compose.yml` do ambiente local, com o arquivo `deploy/producao.yml` por cima. A entrada é o
**Cloudflare Tunnel**: a VPS não abre nenhuma porta para a internet além do SSH.

```
internet ──https──> Cloudflare ──túnel──> cloudflared (na VPS)
                                            ├─ manager.performacloud.com.br    -> bff-service-manager:8081
                                            ├─ smartcloud.performacloud.com.br -> bff-smart-cloud:8082
                                            └─ auth.performacloud.com.br       -> auth-server:9000
```

## 1. A VPS

- Plano com **8 GB de RAM** (na Hostinger, KVM 2). Com os limites do `producao.yml` os serviços somam uns 4,5 GB;
  o resto fica para o sistema e para o build das imagens, que roda na própria VPS e usa bastante memória. Com
  4 GB funciona, mas o build pode ficar lento ou faltar memória. São estimativas, ainda não medidas em produção.
- Sistema: Ubuntu 24.04 (a Hostinger tem o modelo "Ubuntu 24.04 com Docker"; em outro modelo, instale o Docker
  Engine e o plugin compose pelo site do Docker).
- Firewall (hPanel > VPS > Firewall, ou `ufw`): libere só a porta 22 (SSH) de entrada. Os serviços ouvem só em
  127.0.0.1 e o túnel sai da VPS, não entra.
- Entre por SSH com chave, não com senha.

## 2. O domínio no Cloudflare

O túnel publica os domínios pelo DNS do Cloudflare, então `performacloud.com.br` precisa estar com os
**nameservers do Cloudflare** (plano Free basta):

1. No Cloudflare, **Add a domain** > `performacloud.com.br`. Ele importa os registros que já existem: confira
   e-mail (MX, SPF, DKIM) e o site atual antes de seguir.
2. No registro.br (ou onde o domínio foi registrado), troque os servidores DNS pelos dois que o Cloudflare mostrar.
   A troca leva de minutos a algumas horas.

Não é preciso criar os CNAMEs à mão: o Cloudflare cria `manager`, `smartcloud` e `auth` apontando para o túnel
quando você adiciona as rotas no passo 3. Se já existirem registros com esses nomes, apague antes.

## 3. O túnel

1. No painel do Cloudflare: **Networking > Tunnels > Create a tunnel** (tipo Cloudflared), nome `performa-vps`.
2. Na tela de instalação, escolha Docker e copie **só o token** (o texto longo depois de `--token`). Ele vai no
   `.env` como `CLOUDFLARE_TUNNEL_TOKEN`. Não rode o comando que o painel sugere: o `cloudflared` já está no
   `producao.yml`.
3. No túnel, aba **Routes > Add route > Published application**, uma para cada domínio:

   | Subdomínio | Domínio | Service URL |
   | --- | --- | --- |
   | `manager` | performacloud.com.br | `http://bff-service-manager:8081` |
   | `smartcloud` | performacloud.com.br | `http://bff-smart-cloud:8082` |
   | `auth` | performacloud.com.br | `http://auth-server:9000` |

O túnel só aparece como Healthy depois do passo 5.

## 4. Código e `.env`

O repositório é privado. Na VPS, crie uma chave só de leitura e cadastre como **Deploy key** no GitHub
(repositório > Settings > Deploy keys):

```sh
ssh-keygen -t ed25519 -f ~/.ssh/performa_deploy -N ""
cat ~/.ssh/performa_deploy.pub          # cole em Deploy keys (sem permissão de escrita)
GIT_SSH_COMMAND="ssh -i ~/.ssh/performa_deploy" git clone git@github.com:buenothi/performa-platform.git
cd performa-platform/deploy
cp .env.producao.example .env
chmod 600 .env
```

Preencha o `.env`. Cada senha e segredo com `openssl rand -base64 24` (um diferente para cada), a
`PERFORMA_CHAVE_SEGREDOS` com `openssl rand -base64 32`. **Guarde uma cópia do `.env` fora da VPS**
(gerenciador de senhas): sem a `PERFORMA_CHAVE_SEGREDOS`, as credenciais de Integrações de um backup não abrem.

## 5. Subir

```sh
docker compose -f docker-compose.yml -f producao.yml up -d --build
docker compose -f docker-compose.yml -f producao.yml ps        # todos "running" / "healthy"
docker compose -f docker-compose.yml -f producao.yml logs -f cloudflared
```

O primeiro build demora (Maven e Angular). Para não repetir os dois `-f`, dá para criar um atalho:
`echo 'alias dc="docker compose -f docker-compose.yml -f producao.yml"' >> ~/.bashrc`.

Depois:

1. Abra `https://manager.performacloud.com.br`, entre com o `PERFORMA_ADMIN_EMAIL` e troque a senha.
2. Abra `https://smartcloud.performacloud.com.br/conhecer` numa janela anônima: a página de captura abre sem login.
3. Em Configurações: Dados da Performa, Integrações (Slack ou WhatsApp para os alertas), Alertas ("Lead novo
   pela captura") e, em Vendas > Captura, o rodízio.

## 6. Atualizar

```sh
cd ~/performa-platform && GIT_SSH_COMMAND="ssh -i ~/.ssh/performa_deploy" git pull
cd deploy && docker compose -f docker-compose.yml -f producao.yml up -d --build
docker image prune -f
```

As migrações do banco rodam sozinhas quando a Core API sobe. Faça um backup na hora antes de atualizar
(`docker compose ... exec backup backup.sh agora`).

## 7. Backup

O serviço `backup` faz, todo dia às `BACKUP_HORA` (horário de Brasília), um `pg_dump` dos dois bancos
(`performa_auth` e `performa_core`). Guarda 7 dias na VPS (volume `backups`) e manda cada cópia para fora dela
pelo rclone, onde fica 30 dias.

**Destino recomendado: Cloudflare R2** (mesma conta do túnel; os primeiros 10 GB são gratuitos):

1. R2 > **Create bucket** `performa-backups`.
2. R2 > **Manage API tokens** > **Create API token**, permissão *Object Read & Write* só nesse bucket.
3. No `.env`: `BACKUP_S3_ENDPOINT=https://<ID-DA-CONTA>.r2.cloudflarestorage.com`, `BACKUP_S3_CHAVE` (Access Key
   ID), `BACKUP_S3_SEGREDO` (Secret Access Key) e `BACKUP_DESTINO=fora:performa-backups/postgres`.

Outro S3 (AWS, Backblaze B2): troque `BACKUP_S3_PROVEDOR` (`AWS`, `Other`), o endpoint e a região.

Testar na hora e conferir:

```sh
docker compose -f docker-compose.yml -f producao.yml exec backup backup.sh agora
docker compose -f docker-compose.yml -f producao.yml exec backup ls /backups
docker compose -f docker-compose.yml -f producao.yml logs backup
```

Faça também o **snapshot semanal da Hostinger** (hPanel > VPS > Snapshots e backups): ele cobre o resto da VPS
(o `.env`, a chave dos tokens em `auth-chaves`). O Redis guarda só as sessões de login; perdê-lo só pede login
de novo.

## 8. Restaurar um backup

Apaga os dados atuais dos dois bancos e põe os do backup.

```sh
dc="docker compose -f docker-compose.yml -f producao.yml"
$dc stop auth-server core-api bff-service-manager bff-smart-cloud
$dc exec backup ls /backups                                          # escolha a pasta
$dc exec backup restaurar.sh /backups/2026-12-15_0300
# ou, de fora da VPS:  $dc exec backup restaurar.sh fora:performa-backups/postgres/2026-12-15_0300
$dc up -d
```

**Numa VPS nova:** suba tudo uma vez antes de restaurar (passo 5). A primeira subida cria os bancos e o papel
`performa_app`, que o backup referencia. Depois pare os serviços e restaure como acima, com o mesmo `.env` da VPS
antiga (principalmente a `PERFORMA_CHAVE_SEGREDOS`).

Teste uma restauração pelo menos uma vez, de preferência numa VPS de teste, antes de precisar dela.

## Problemas comuns

- **Túnel Inactive/Down:** `logs cloudflared`. Token errado ou o `.env` sem `CLOUDFLARE_TUNNEL_TOKEN`.
- **Erro 502 num domínio:** a rota aponta para um serviço que ainda não subiu (`ps`) ou com o nome/porta errado.
- **Login volta com erro de redirect_uri:** `DOMINIO_MANAGER` / `DOMINIO_SMART_CLOUD` diferentes do endereço
  aberto no navegador. Depois de corrigir o `.env`, `up -d` de novo.
- **Serviço reiniciando sozinho:** `docker stats` e `logs`. Se for memória (`OOMKilled`), aumente o `mem_limit`
  daquele serviço no `producao.yml` ou a RAM da VPS.
