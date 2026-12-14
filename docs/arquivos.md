# Arquivos (contratos e anexos)

Módulo `arquivos` da Core API e a tela **Configurações > Armazenamento** do Service Manager. Guarda os PDFs dos
contratos (gerados ao enviar para aceite, e os aceitos) e, quando existirem, os outros anexos.

## Como funciona

- **Destinos:** banco de dados (padrão), **S3 / MinIO** (S3 da AWS ou compatível: MinIO na VPS, Cloudflare R2,
  Wasabi), **Google Drive** e **Dropbox**. Nada exclusivo da AWS: o mesmo adaptador S3 fala com o MinIO.
- **Credenciais:** cada destino externo é uma integração em **Configurações > Integrações** (S3 / MinIO, Google
  Drive, Dropbox). Chaves e tokens ficam cifrados com `PERFORMA_CHAVE_SEGREDOS`, como Asaas e Clicksign.
- **Escolha:** em **Configurações > Armazenamento** o administrador escolhe o destino dos arquivos **novos**. Antes de
  trocar, a Core API grava, lê e apaga um arquivo de teste; se falhar, a tela mostra o motivo e nada muda.
- **Índice:** a tabela `arquivos.arquivo` diz onde cada arquivo está (destino, id lá dentro, tamanho, SHA-256). Por
  isso trocar de destino não quebra nada: cada PDF continua abrindo de onde está.
- **Migração:** o botão "Mover … para <destino>" leva os arquivos que estão em outro destino. Para cada um: lê da
  origem, grava no destino, lê de volta, confere o SHA-256, aponta o índice para a cópia nova e só então apaga a
  antiga. No Drive, apagar vai para a lixeira (30 dias). Um arquivo que falha fica onde está e aparece na tela.
- **Se o destino cair:** ao enviar um contrato com o Drive fora do ar (ou o token revogado), o PDF vai para o banco e
  o envio segue; o log registra o motivo e o arquivo aparece como "fora do destino" para a próxima migração.
- **Organização para pessoas:** no Drive e no Dropbox os contratos ficam em `Contratos/<Razão social>/<número> -
  <id>.pdf`. No S3, a chave é técnica: `[prefixo/]contratos/<empresa>/<contrato>/<documento>.pdf`.
- **Isolamento:** o índice e o conteúdo no banco têm RLS por empresa, como os contratos. O cliente lê o PDF da
  própria empresa; as credenciais do destino são lidas pela Core API como sistema (o cliente nunca as vê).

## Configurar cada destino

### S3 / MinIO

1. Crie um bucket **privado**, de preferência com versionamento ligado.
2. Crie uma chave de acesso só para esse bucket, com `s3:PutObject`, `s3:GetObject` e `s3:DeleteObject` em
   `arn:aws:s3:::<bucket>/*`.
3. Em Integrações > S3 / MinIO: **Endereço do serviço** vazio para a AWS (ou `https://minio.seudominio.com.br`,
   `https://<conta>.r2.cloudflarestorage.com`), região (`us-east-1` serve para o MinIO), bucket, prefixo opcional,
   access key e secret. Ligue e salve.

Local: `docker compose --profile minio up -d minio`, console em http://localhost:9001 (usuário e senha de
`MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD` no `deploy/.env`). Crie o bucket e uma access key pelo console. Na
integração, o endereço é `http://minio:9000` (rede interna do Compose).

### Google Drive

O Drive usa OAuth de uma conta Google (a conta onde a pasta está).

1. No [Google Cloud Console](https://console.cloud.google.com/): crie um projeto, ative a **Google Drive API** e
   configure a tela de consentimento OAuth. **Publique o app ("Em produção")**: em "Teste", o refresh token vence
   em 7 dias. Para uso só da Performa não precisa passar pela verificação do Google (aparece um aviso no
   consentimento, uma vez).
2. Em Credenciais, crie um **ID do cliente OAuth** do tipo "Aplicativo da Web" com o URI de redirecionamento
   `https://developers.google.com/oauthplayground`.
3. No [OAuth Playground](https://developers.google.com/oauthplayground): engrenagem > "Use your own OAuth
   credentials" com o client ID e o secret; no passo 1 informe o escopo `https://www.googleapis.com/auth/drive`,
   autorize com a conta da pasta e, no passo 2, troque o código pelos tokens. Copie o **refresh token**.
4. Crie a pasta no Drive (pode ser num drive compartilhado) e copie o ID do final do endereço
   (`drive.google.com/drive/folders/<ID>`).
5. Em Integrações > Google Drive: ID da pasta, client ID, client secret e refresh token. Ligue e salve.

### Dropbox

1. Em [dropbox.com/developers/apps](https://www.dropbox.com/developers/apps), crie um app (acesso "App folder" é o
   mais seguro). Em Permissions marque `files.content.write` e `files.content.read` e salve.
2. Abra no navegador, logado na conta:
   `https://www.dropbox.com/oauth2/authorize?client_id=<APP_KEY>&response_type=code&token_access_type=offline`
   e copie o código.
3. Troque o código pelo refresh token:
   `curl https://api.dropboxapi.com/oauth2/token -d code=<CODIGO> -d grant_type=authorization_code -u <APP_KEY>:<APP_SECRET>`
4. Em Integrações > Dropbox: pasta (ex.: `/Performa`, opcional), app key, app secret e o `refresh_token` da
   resposta. Ligue e salve.

## API

`/api/v1/configuracoes/armazenamento` (GET, PUT com If-Match), `.../testar` (POST) e `.../migracao` (POST, 202).
Contrato em [openapi.yaml](api/openapi.yaml). Lê com `configuracoes:ler`; muda com `configuracoes:editar`.

Para outros módulos: a API pública `arquivos.Arquivos` (`guardar` e `ler`). Quem guarda passa a empresa, uma chave
única e estável e, se quiser, o caminho para pessoas (pastas no Drive/Dropbox).

## Fica para depois

- Botão "Conectar com Google/Dropbox" (fluxo OAuth pela própria tela, sem copiar refresh token).
- Anexos da ficha da empresa (o módulo já serve; falta a tela de upload).
- Retenção: hoje nada é apagado do destino a não ser na migração.
- Migração que sobreviva a reinício da Core API (hoje, se reiniciar no meio, basta clicar de novo: os já movidos
  não repetem).
