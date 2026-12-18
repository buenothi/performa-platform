# API simulada

Para ver e testar o layout das duas faces sem subir Postgres, Auth Server, Core API e BFF.
O login também é simulado: ao abrir a face, aparece uma tela para escolher com quem entrar.

```bash
cd web
npm ci
npm run dev:service-manager   # http://localhost:4200, usuários do time
npm run dev:smart-cloud       # http://localhost:4201, usuários de cliente
```

Dá para rodar as duas ao mesmo tempo, em dois terminais. A API simulada sobe junto com a primeira e é
compartilhada: um contato criado no Service Manager aparece no Smart Cloud. Ctrl+C encerra.

## Usuários e login

- **Service Manager**: as pessoas de Configurações > Usuários. Thiago Bueno (Administrador) e Mariana Costa
  (Comercial) entram; Juliana (desativada) e Pedro (convite pendente) aparecem bloqueados.
- **Smart Cloud**: na Silva & Moraes, Carla (Administrador da empresa), Roberto (Financeiro) e Ana Paula
  (Consulta); na Sorriso Pleno, Dra. Juliana (Administradora), para ver que cada cliente só enxerga a própria
  empresa.
- **Sair** (menu da conta) volta para a tela de escolha. As duas faces têm sessões separadas, então dá para
  ficar logado como time numa aba e como cliente na outra.
- As permissões seguem o mesmo mapa de `Permissoes.java` da Core API, e a API simulada recusa (403) o que o
  papel não pode, como a de verdade. Se mudar o mapa lá, mude em `sessoes-simuladas.mjs`.
- **Convite**: cadastre alguém em Configurações > Usuários, copie o link (`http://localhost:4200/convite/...`)
  e abra numa janela anônima. Ao "salvar a senha" a pessoa fica ativa e já entra; o link vale uma vez só.
  Mudar o papel ou desativar alguém vale na hora para a sessão dela, como no BFF.

## O que tem

- 10 empresas, uma em cada estágio do ciclo (Lead a Encerrado), de segmentos diferentes, com e sem
  endereço de cobrança, uma pessoa física.
- Contatos com papéis variados. A empresa do cliente (Silva & Moraes) fica com o cadastro pela metade, para
  ver as pendências: sem quantidade de usuários, CEP sem código IBGE e sem signatário.
- Contratos: um modelo publicado ("Prestação de serviços gerenciados"), um rascunho pronto para enviar
  (Sorriso Pleno) e um contrato aguardando aceite na empresa do cliente, para ver o aceite no Smart Cloud.
  A prévia imita o motor de modelos (troca variáveis e repete `{{#each itens}}`) e o link do PDF abre o
  contrato em HTML. Código em `contratos-simulados.mjs`.
- Vendas: 10 leads em todos os estágios do funil (LinkedIn, Instagram, WhatsApp, indicação...), com tarefas
  atrasadas, de hoje e próximas, e linha do tempo. Thiago e Mariana são os responsáveis. Converter um lead
  (ficha do lead › Converter em empresa) cria a empresa e o contato. Código em `vendas-simuladas.mjs`.
- Financeiro (`financeiro-simulado.mjs`): o plano de contas sai da própria migração V18. Três contratos
  (Beta, Delta e a Maria Aparecida, suspensa) faturam há três meses; a Maria ficou devendo, para ver a
  inadimplência. Há capital integralizado, despesas pagas e a pagar, e os relatórios fecham (débitos =
  créditos, ativo = passivo + PL). O Asaas fica desligado: enviar ao banco mostra o erro de banco não
  configurado e a baixa é à mão. Thiago (Administrador) vê tudo; Mariana (Comercial) não vê o módulo.
- Alertas e lembretes (`notificacoes-simuladas.mjs`): Slack ligado em Integrações, três alertas ligados e
  um histórico com um envio que falhou, para ver o "Reenviar". Nada sai de verdade: "Enviar teste", suspender
  ou encerrar uma empresa e os lembretes só aparecem no histórico de Configurações > Alertas.
- Armazenamento (Configurações > Armazenamento): começa no banco com os PDFs dos contratos; a integração
  S3 / MinIO já vem ligada, então dá para trocar o destino e ver a migração andar (um arquivo a cada 400 ms).
  Drive e Dropbox aparecem indisponíveis até você ligar a integração. Bucket `erro` simula o teste falhando.
- Histórico, consulta de CNPJ e de CEP (qualquer número válido devolve um cadastro de exemplo).
- Tudo que você cadastra, edita ou remove vale até parar o processo; ao subir de novo, os dados voltam ao
  original.

`MOCK_ATRASO_MS` muda o atraso das respostas (padrão 250 ms, para ver os esqueletos de carregamento):
`MOCK_ATRASO_MS=2000 npm run dev:smart-cloud`.

## Como funciona

`api-simulada.mjs` é um servidor Node sem dependências que imita as rotas de `docs/api/openapi.yaml`:
porta 3901 atende o Service Manager e 3902 o Smart Cloud. `proxy.*.json` faz o `ng serve` mandar `/api`,
`/logout`, o login (`/oauth2`, `/mock`) e o convite (`/convite`) para a porta certa. `sessoes-simuladas.mjs`
faz o papel do BFF e do Auth Server: sessão por cookie, tela de login, convite e permissões por papel. Rota nova no contrato precisa entrar aqui também para aparecer
na simulação; o que não estiver simulado responde 404 com o nome da rota.

Isto é só para desenvolvimento de tela: não vai para o build nem para as imagens Docker.

## macOS antigo

O `dev:*` usa o Sass em JavaScript (`NG_BUILD_SASS_EMBEDDED=0`), porque o binário do `sass-embedded` só roda
a partir do macOS 14. Para `npm run build` ou `start:*` num macOS mais antigo, use a mesma variável:
`NG_BUILD_SASS_EMBEDDED=0 npm run build`.

## Agenda

O Google Agenda vem ligado em Configurações > Integrações e o Outlook, desligado (ligue para testar). **Conectar**
não sai do `ng serve`: a API simulada faz o papel do Google/Microsoft, volta para `/agenda?conexao=ok` e devolve
compromissos de exemplo em toda semana. As conexões ficam em memória, por pessoa.

## Captura de leads

**Captura de leads:** `http://localhost:4201/conhecer?utm_source=instagram&utm_medium=bio` abre sem login (como no BFF do Smart Cloud). O lead aparece em Vendas no Service Manager, com o responsável do rodízio (Vendas › Captura) e o alerta em Configurações › Alertas.
