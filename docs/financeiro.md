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

## O que ainda não faz

- NFS-e (o Asaas emite; falta ligar), apuração/encerramento do exercício e bloqueio de período fechado.
- Estorno do pagamento de uma despesa e baixa parcial de cobrança.
- Perda com inadimplente (baixa para 4.2.2.03) é um lançamento manual por enquanto.
- Compra de bem lançada como despesa sai como atividade operacional no fluxo (passa por Fornecedores); para
  sair como investimento, lance direto D Imobilizado / C Banco.
- O cliente ainda não vê os boletos no Smart Cloud.

## Sem Docker

`npm run dev:service-manager` traz o Financeiro simulado (`web/mock/financeiro-simulado.mjs`), com o mesmo
plano de contas da V18, três contratos faturando há três meses, uma cliente inadimplente e despesas.
