# Configurações (Service Manager)

Item **Configurações** (engrenagem) no fim do menu do Service Manager. Aparece só para quem tem
`configuracoes:ler`, hoje o papel `PERFORMA_ADMIN`. Cada ajuste é uma aba com rota própria
(`/configuracoes/<aba>`); para um ajuste novo, acrescente a aba em `ModuloConfiguracoes` e a rota em
`app.routes.ts`.

## Usuários

Pessoas do time Performa que entram no Service Manager. Os usuários moram no **Auth Server** (ADR-0004);
o BFF encaminha `/api/v1/usuarios/**` para lá com o token do administrador
([contrato](api/usuarios-auth-server.yaml)). Clientes entram pelo Smart Cloud e não aparecem aqui.

- **Novo usuário:** nome, e-mail e papéis. O sistema gera um **link de convite** (prazo da aba Acesso, uso único) que o
  administrador copia e manda à pessoa (WhatsApp, e-mail). Pelo link a pessoa cria a própria senha
  (mínimo 12 caracteres) em `auth.../convite/<token>`. A senha nunca passa pelo administrador e o banco
  guarda só o hash do token.
- **Gerar link para nova senha:** mesmo mecanismo, para quem esqueceu a senha ou perdeu o convite. Invalida
  os links anteriores.
- **Editar nome e papéis:** as sessões abertas da pessoa caem e os papéis novos valem no próximo login.
- **Desativar / reativar:** desativar derruba as sessões na hora e invalida links pendentes.
- Travas: ninguém desativa a si mesmo nem tira o próprio papel de administrador, e o time sempre mantém
  pelo menos um administrador ativo. O e-mail não muda depois do cadastro.

Papéis: Administrador, Comercial, Financeiro, Jurídico e Técnico. O que cada um pode fazer está em
`core-api/.../shared/Permissoes.java`.

**Ainda não tem:** envio automático do convite por e-mail (precisa de um provedor de e-mail) e a
verificação em duas etapas (TOTP), que o ADR-011 exige para o time. As duas entram com a etapa de login
Microsoft/Google e MFA.

## Acesso

Regras do Auth Server para o time (`identidade.configuracao_acesso`, `/api/v1/usuarios/regras-de-acesso`):

- **Validade do link de convite:** de 1 a 720 horas (padrão 72 h, ou `performa.auth.convite-validade`).
- **Domínios de e-mail liberados:** vazio aceita qualquer domínio; com itens, só e-mails desses domínios
  viram usuário do time. Não mexe em quem já existe. O login com Microsoft e Google (ADR-011) vai usar a
  mesma lista para decidir quem entra por eles.

## Serviços e preços

Módulo `catalogo` da Core API (`/api/v1/catalogo/servicos`). Cada serviço tem código fixo
(ex.: `whatsapp_oficial`, para provisionamento e integrações), nome, descrição, cobrança (`MENSAL` ou
`POR_USUARIO`), valor mensal e valor de implantação. Serviço não se apaga: sai das listas ao ser
desativado. No contrato, **Adicionar do catálogo** preenche o item (em `POR_USUARIO`, a quantidade parte do
número de usuários da empresa); os valores continuam editáveis por contrato e mudar o catálogo não altera
contratos já feitos. Todo o time lê (`catalogo:ler`); só o administrador edita (`catalogo:editar`).

## Integrações

Credenciais de Asaas, Clicksign, WhatsApp oficial (Meta Cloud API), Evolution API, Slack, Microsoft Teams e dos
destinos de arquivos (S3 / MinIO, Google Drive e Dropbox, ver [arquivos.md](arquivos.md)) e dos apps OAuth do Google
Agenda e do Outlook (`/api/v1/configuracoes/integracoes`). Os dois últimos ligam a [Agenda](agenda.md), em que cada
pessoa conecta a própria conta; o passo a passo para criar os apps está lá. Slack e Teams guardam a URL do webhook como segredo, porque quem tem a URL
consegue postar no canal. Parâmetros (IDs, URL) ficam em claro; chaves e tokens são cifrados
com AES-256-GCM pela Core API antes de ir ao banco, com a chave `PERFORMA_CHAVE_SEGREDOS`
(`openssl rand -base64 32`). A API nunca devolve um segredo: só diz se está preenchido e os 4 últimos
caracteres. Sem a chave no servidor, a tela avisa e não aceita segredos. **Perder a chave = digitar as
credenciais de novo**: guarde-a fora do servidor, junto com o plano de backup.

Os módulos que forem falar com esses serviços pegam as credenciais pela API pública
`configuracoes.Integracoes#ativa(tipo)`, que só devolve integração ligada. Quem precisa guardar segredos próprios
(ex.: os tokens de agenda de cada pessoa) usa `configuracoes.Segredos`, com a mesma chave. O "Enviar teste" dos canais de alerta
fica em [Alertas](notificacoes.md); o das outras integrações entra com o primeiro módulo que usar cada uma.

## Telefonia

Central em nuvem (PABX) e o ramal de cada pessoa do time, para o softphone do Service Manager. Ver
[telefonia.md](telefonia.md).

## Armazenamento

Onde ficam os PDFs dos contratos e os anexos: banco (padrão), S3 / MinIO, Google Drive ou Dropbox. Escolher um
destino testa a conexão antes; a migração move os arquivos antigos conferindo o hash. Detalhes e passo a passo de
cada destino em [arquivos.md](arquivos.md).

## Dados da Performa

A Performa como contratada nos contratos: razão social, nome fantasia, CNPJ, endereço em uma linha,
e-mail, telefone e site. Módulo `configuracoes` da Core API, com a API pública `ConfiguracoesDaPerforma`
que o módulo Contratos usa ao montar `{{performa.razao_social}}`, `{{performa.documento}}` e
`{{performa.endereco}}`. Até alguém salvar, valem as variáveis `PERFORMA_*` do `deploy/.env`. Contratos já
gerados não mudam (o PDF guardado é o que foi gerado).
