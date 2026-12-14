# Contratos e modelos

Módulo `contratos` da Core API (ADR-0006, ADR-0007, ADR-0010, ADR-0012) e as telas nas duas faces.

## Como funciona

1. **Modelo** (Service Manager › Modelos de contrato, permissão `modelos:editar`): HTML com variáveis
   Handlebars. O editor lista o catálogo de variáveis e insere no cursor; a prévia usa dados de exemplo.
   Salvar grava um rascunho; **publicar** cria uma versão imutável e só aceita variáveis do catálogo.
   Campos `{{manual.nome}}` são preenchidos em cada contrato.
2. **Contrato** (ficha da empresa › Novo contrato, `contratos:editar`): usa a última versão publicada do
   modelo. Itens são texto livre (descrição, quantidade, valor mensal por unidade, implantação) até existir o
   catálogo de produtos. A prévia mostra o documento preenchido e o que falta.
3. **Enviar para aceite**: gera o HTML sanitizado, o PDF (OpenHTMLtoPDF), guarda o PDF e o SHA-256 e muda
   para `AGUARDANDO_ASSINATURA`. Com pendência (signatário, ponto focal, campo obrigatório vazio), responde 422.
4. **Aceite simples** (Smart Cloud › Contratos, `contratos:aceitar`, só CLIENTE_ADMIN): o cliente abre o PDF,
   marca "Li e concordo" e aceita. O aceite confirma o hash do documento lido e grava data, usuário e IP.
   **Pedir ajustes** devolve o contrato a rascunho com o motivo na linha do tempo.
5. **Ativação**: se a vigência já começou, o aceite ativa na hora; senão, um job diário (00:10, horário de
   Brasília, `performa.contratos.ativacao-cron`) ativa no dia. Quem tem `contratos:ativar` pode antecipar.
   Ativar publica `ContratoAtivado` (para o provisionamento, ADR-0010) e leva a empresa ao estágio Ativo.

Estados: `RASCUNHO → AGUARDANDO_ASSINATURA → ASSINADO → ATIVO`, com `CANCELADO` antes do aceite e a volta
de `AGUARDANDO_ASSINATURA` para `RASCUNHO` (reabrir ou pedido de ajustes do cliente). Cada mudança vai para a
linha do tempo do contrato e para o histórico da empresa.

## Configuração

Os dados da Performa como contratada ficam em **Configurações > Dados da Performa** no Service Manager
(ver [configuracoes.md](configuracoes.md)). Até alguém salvar lá, valem as variáveis de ambiente
(`deploy/.env`): `PERFORMA_RAZAO_SOCIAL`, `PERFORMA_CNPJ` e `PERFORMA_ENDERECO`. Sem CNPJ e endereço, todo
contrato fica com pendência e não pode ser enviado.

## Segurança

- Tabelas no schema `contratos` com RLS: contrato e anexos por empresa; modelos só para o time Performa.
- O template não aceita parciais (`{{>`) nem saída sem escape (`{{{ }}}`, `{{&`); o HTML gerado passa por
  uma lista de tags permitidas (jsoup) antes de virar prévia ou PDF. A prévia roda num iframe com `sandbox`.
- O PDF vai para o destino escolhido em Configurações > Armazenamento (banco, S3/MinIO, Google Drive ou
  Dropbox), pelo módulo Arquivos. Ver [arquivos.md](arquivos.md).

## Fica para depois

- Clicksign (a porta `ProvedorAssinatura` já existe; hoje só `ACEITE_SIMPLES`).
- Catálogo de produtos e preços nos itens; proposta comercial e aditivos.
- Revisão jurídica como etapa (estado "Em revisão") e anexos compostos.
- Gerar o PDF em fila, se o volume pedir.
