# Financeiro (livro-caixa, receitas, despesas, ativo e passivo)

Módulo `financeiro` da Core API (ADR-0012, hexagonal), migração `V18__financeiro.sql`, e as telas em
Service Manager › Financeiro. Só o time Performa enxerga (RLS `OPERADOR`).

| Permissão | Quem tem | O que libera |
|---|---|---|
| `financeiro:ler` | PERFORMA_ADMIN, PERFORMA_FINANCEIRO | Telas, listas e relatórios |
| `financeiro:editar` | PERFORMA_ADMIN, PERFORMA_FINANCEIRO | Lançar, estornar, cobrar, receber, pagar, rodar a rotina |
| `financeiro:configurar` | PERFORMA_ADMIN, PERFORMA_FINANCEIRO | Criar e editar contas, contas da automação, regras do faturamento |

## Escrituração

- **Partidas dobradas** (ITG 2000): todo lançamento tem ao menos um débito e um crédito, e a soma dos débitos
  é igual à dos créditos. O banco confere de novo no fim da transação (gatilho `financeiro.conferir_partidas`).
- Lançamento **não se apaga nem se edita**: o banco só concede `select`/`insert` (e `update` na coluna
  `estornado_por`). Erro se corrige com **estorno**, um lançamento inverso com o histórico "Estorno do
  lançamento nº N - motivo". Só lançamentos manuais se estornam à mão; os da automação se desfazem cancelando
  a cobrança ou a despesa.
- Numeração sequencial (`numero`), data, histórico, documento e origem (Manual, Faturamento, Recebimento,
  Despesa, Pagamento, Estorno). Isso é o **Diário** (aba Lançamentos).
- **Livro-caixa** = razão das contas marcadas como "caixa e bancos" (disponibilidades), com saldo inicial,
  entradas, saídas e saldo linha a linha. Transferência entre caixa e bancos não aparece (não muda o total).

## Plano de contas

Os quatro submódulos pedidos viraram os grupos do plano. O Patrimônio Líquido fica dentro do grupo 2, como
no balanço (Lei 6.404, art. 178):

| Código | Grupo | Aba |
|---|---|---|
| 1 | Ativo | Ativo |
| 2 (2.1, 2.2) | Passivo circulante e não circulante | Passivo |
| 2.3 | Patrimônio líquido | Passivo |
| 3 | Receitas | Receitas (cobranças) |
| 4 | Custos e despesas | Despesas |

- O plano inicial (~110 contas) vem da migração e é um ponto de partida para prestadora de serviços. Pode
  criar contas livremente: código = código da mãe + "." + número (a tela sugere o próximo).
- **Sintética** agrupa e soma; **analítica** recebe lançamentos. Natureza devedora ou credora (credora no
  ativo = retificadora, como "(-) Perdas estimadas"), escolhida na criação.
- Cada conta herda da mãe a **linha da DRE** e a **atividade do fluxo de caixa** (operacional, investimento,
  financiamento), e pode mudar. Contas usadas não se excluem: desative.
- **Contas da automação** (Plano de contas › fim da página): qual conta o faturamento, os recebimentos e as
  despesas usam (Clientes a receber, Banco de cobrança, Receita de mensalidades, Tarifas...). Conta com papel
  não se desativa.

## Receitas: faturamento dos contratos ativos

A **rotina diária** (06:00, `performa.financeiro.rotina-cron`) faz, nesta ordem:

1. **Fatura** cada contrato em vigor (`contratos.Contratos.emVigor()`): mensalidade de cada competência
   desde "Faturar desde" até o mês cujo vencimento cai dentro da antecedência (padrão 10 dias), mais a
   implantação no primeiro mês. Uma cobrança por contrato, tipo e competência (índice único). O vencimento é o
   dia configurado (padrão 10), nunca antes de hoje + 3.
2. **Reconhece a receita na competência**: D Clientes a receber / C Receita (regime de competência).
3. **Envia ao banco** as que ainda não foram (Asaas), se o envio automático estiver ligado.
4. **Traz os pagamentos** do banco e dá baixa: D Banco de cobrança (líquido) e D Tarifas / C Clientes; juros e
   multa recebidos a mais vão para 3.3.1.01, desconto a menos para 3.2.1.02.
5. **Marca as vencidas** e recalcula a **adimplência** (Visão geral: inadimplente = tem cobrança vencida).

"Rodar agora" (Visão geral) executa a mesma rotina. Cobrança avulsa, baixa à mão (Pix, transferência) e
cancelamento (estorna a receita e cancela no banco) ficam em Receitas › Ações.

### Asaas

1. Configurações › Integrações › Asaas: chave da API, ambiente (Sandbox ou Produção) e um token do webhook
   inventado por você.
2. No painel do Asaas, Integrações › Webhooks › Cobranças: URL
   `https://smartcloud.performacloud.com.br/api/v1/publico/financeiro/asaas`, o mesmo token em "Token de
   autenticação", eventos de cobrança. O BFF do Smart Cloud repassa a rota pública sem cookie; a Core API recusa
   (401) sem o token certo.
3. O cliente no Asaas é criado na primeira cobrança (CNPJ/CPF, razão social, e-mail do contato Financeiro ou
   do Focal, `externalReference` = id da empresa). Multa e juros das regras (multa até 2%, CDC art. 52) vão na
   cobrança. Sem Asaas ligado, tudo funciona com baixa à mão.

Outro banco: implementar a porta `GatewayDeCobranca` (criar, consultar, cancelar) num adaptador novo.

### Pendências do contas a receber e a pagar (Receitas › Ações, Despesas › Ações)

- **Receber uma parte** (só cobrança fora do banco: a do Asaas tem o valor cheio lá): D Banco / C Clientes pelo
  que entrou; a cobrança segue em aberto pelo saldo. Com baixa parcial, não se cancela: recebe-se o saldo ou
  baixa-se como perda.
- **Desfazer recebimento** (só baixa à mão): estorna o lançamento do recebimento e a cobrança volta a ficar em
  aberto. Pagamento confirmado pelo Asaas não se desfaz aqui.
- **Baixar como perda** (só vencida): cancela no Asaas, para o cliente não ser mais cobrado, e lança D Perdas com
  clientes (4.2.2.03) / C Clientes pelo saldo, com origem PERDA. A receita e a nota continuam valendo.
- **Desfazer pagamento** de despesa: estorna o pagamento e a despesa volta a ficar a pagar.

## NFS-e (Notas fiscais)

A nota sai **pelo Asaas** (API `/v3/invoices`), na prefeitura cadastrada na conta do Asaas (Minha conta › Notas
fiscais). Em **São Paulo** isso significa:

| Regime da Performa | Onde a nota é emitida |
|---|---|
| Lucro Presumido ou Real | Nota Fiscal Paulistana (sistema da PMSP) |
| Simples Nacional (ME/EPP), desde 01/11/2026 | Emissor Nacional (Resolução CGSN 191/2026) |
| MEI | Emissor Nacional (desde 2023) |

O código não muda entre os dois casos: quem decide é a configuração fiscal da conta no Asaas. No Emissor
Nacional, o serviço vai pelo **código** (`municipalServiceCode`); na Paulistana, pode ir pelo id da lista do
Asaas (`GET /v3/fiscalInfo/services`) ou pelo código.

**Regras da NFS-e** (Receitas › Regras da NFS-e, `financeiro:configurar`):

- Emitir automaticamente **quando a cobrança é paga** (padrão), **quando é gerada**, ou só à mão; e a partir de
  qual competência (o passado não ganha nota automática).
- Serviço (código e/ou id da lista, nome), texto da nota com `{{descricao}}`, `{{competencia}}`,
  `{{contrato}}` e `{{empresa}}`, observações.
- Alíquotas: ISS (São Paulo: 2% a 5%), PIS, COFINS, CSLL, IR, INSS. ISS retido pelo tomador não é tratado: a nota
  vai sempre sem retenção.
- Reforma tributária (IBS/CBS): código NBS, situação tributária, classificação e indicador da operação, que só
  vão ao Asaas quando preenchidos. Obrigatórios para o regime regular desde 01/10/2026 e para o Simples a partir
  de 01/01/2027: preencha com o contador.
- **Provisão dos tributos**: com ela ligada, a nota autorizada lança D Tributos sobre a receita (3.2.1.01, dedução
  na DRE) / C Tributos a recolher (2.1.3.01) pela alíquota informada (no Simples, a efetiva do DAS). A nota
  cancelada estorna a provisão.

**Fluxo:** a rotina diária (e o aviso de pagamento do Asaas) agenda a nota e pede a autorização na hora
(`/invoices/{id}/authorize`). A prefeitura responde pelo webhook (mesma URL das cobranças; ligue também os eventos
de **notas fiscais** no painel do Asaas), e a rotina consulta as que ficaram agendadas ou em cancelamento. Uma
cobrança tem no máximo uma nota viva. Nota com erro pode ser reenviada (Receitas › Ações › Emitir a NFS-e de
novo); cancelar a cobrança pede o cancelamento da nota. A aba **Notas fiscais** lista tudo, com PDF e XML.

Outro emissor: implementar a porta `EmissorDeNotas` num adaptador novo.

## Fechamento (aba Fechamento, `financeiro:configurar`)

- **Fechar o período até uma data** (ex.: o mês conferido com o contador): nenhum lançamento entra com data até
  ela. O banco de dados confere também (gatilho em `financeiro.lancamento`). O que a automação gerar para antes
  disso (um pagamento avisado com atraso, a mensalidade de uma competência fechada) entra no primeiro dia aberto.
- **Encerrar o exercício** (Lei 6.404, art. 189 a 191; ITG 2000): só depois de 31/12 e com os anos anteriores
  encerrados. Em 31/12 um lançamento de origem ENCERRAMENTO zera cada conta de receita e de custo/despesa contra
  Lucros ou prejuízos acumulados (2.3.3.01) e o período fica fechado até 31/12. A DRE do ano continua mostrando o
  resultado (ela ignora o encerramento); o balancete de 31/12 mostra as contas de resultado zeradas.
- **Reabrir** (só o último encerrado, com motivo): volta o fechamento para 31/12 do ano anterior e estorna a
  apuração. Depois de corrigir, encerre de novo.

## Despesas, ativo e passivo

- **Despesa** (contas a pagar): D conta de custo/despesa (ou do ativo, para compra de bem) / C Fornecedores na
  competência; o **pagamento** faz D Fornecedores / C Banco. "Já está paga" registra os dois de uma vez.
  Cancelar estorna.
- **Ativo** e **Passivo**: contas do grupo com o saldo de hoje; cada uma abre o razão. Capital, empréstimos,
  aplicações e transferências entram por Lançamentos.

## Relatórios (Relatórios, com CSV e impressão/PDF)

| Relatório | Base |
|---|---|
| Livro-caixa | Disponibilidades, por período, ou uma conta só |
| Razão | Qualquer conta (sintética soma as de baixo) |
| Balancete de verificação | Saldo anterior, débitos, créditos, saldo atual; confere débitos = créditos |
| Balanço patrimonial | Lei 6.404, art. 178; o resultado ainda não apurado aparece no PL |
| DRE | Lei 6.404, art. 187 e NBC TG 26, pela linha da DRE de cada conta |
| Fluxo de caixa | Método direto (NBC TG 03), por atividade da contrapartida, e mês a mês |

O CSV usa `;` e vírgula decimal (abre direto no Excel em português).

## Smart Cloud: Faturas

O cliente com `minha-empresa:financeiro` (Administrador e Financeiro do cliente) vê em **Faturas** as cobranças
da empresa: as em aberto com o link de pagamento do Asaas (boleto, Pix ou cartão) e as pagas com o PDF e o XML da
NFS-e autorizada. Canceladas não aparecem; a baixa como perda aparece como vencida. A rota é
`GET /api/v1/minha-empresa/faturas`, e o RLS do banco limita à empresa do token.

## O que ainda não faz

- ISS retido pelo tomador e retenções federais na contabilidade (a nota sai sem retenção).
- Desfazer uma baixa parcial (estorne o lançamento à mão) e desfazer recebimento confirmado pelo Asaas.
- Compra de bem lançada como despesa sai como atividade operacional no fluxo (passa por Fornecedores); para
  sair como investimento, lance direto D Imobilizado / C Banco.

## Sem Docker

`npm run dev:service-manager` traz o Financeiro simulado (`web/mock/financeiro-simulado.mjs`), com o mesmo
plano de contas da V18, três contratos faturando há três meses, uma cliente inadimplente e despesas, notas
fiscais (uma com erro) e o fechamento. No Smart Cloud, entre como Marcos Teixeira (Beta Contábil) para ver as
faturas com nota.
