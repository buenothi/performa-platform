# Vendas (funil de leads)

Módulo `vendas` da Core API (ADR-0012, hexagonal) e as telas em Service Manager › Vendas. Serve para o time
organizar quem chega das campanhas (Facebook, Instagram, LinkedIn, WhatsApp, Google, site, indicação, evento,
prospecção ativa) até virar cliente.

## Como funciona

1. **Lead** (`vendas:editar`, PERFORMA_ADMIN e PERFORMA_COMERCIAL): pessoa, empresa (opcional), contatos,
   canal, campanha, valor mensal estimado, responsável. Entra no estágio **Novo**.
2. **Funil** (Vendas › Funil): quadro com as colunas Novo, Em contato, Qualificado, Proposta, Negociação,
   Ganho e Perdido. Arrastar o cartão (ou o menu "Mover para" do cartão, que funciona no teclado e no celular)
   muda o estágio. **Perdido** pede o motivo. Ganho e Perdido mostram só os últimos 30 dias. No topo: leads em
   aberto, valor em aberto, quantos têm tarefa atrasada, ganhos e conversão em 30 dias. Filtros por canal,
   "Meus leads" e busca (nome, empresa, e-mail, campanha) ficam na URL.
3. **Tarefas** de prospecção e follow-up (ligação, WhatsApp, e-mail, reunião, mensagem em rede social) com
   prazo e responsável. O cartão mostra a próxima e se está atrasada; Vendas › Tarefas lista as minhas (ou do
   time) em Atrasadas, Hoje e Próximas. Concluir pede uma nota opcional e leva a tarefa para a linha do tempo.
4. **Linha do tempo** do lead: notas e contatos registrados à mão, mais o que o sistema anota (cadastro,
   mudança de estágio com motivo, troca de responsável, tarefa concluída, conversão).
5. **Converter em empresa**: a ficha do lead leva a Nova empresa com `?lead=<id>`. A tela já traz o documento
   (e busca o CNPJ na Receita), a razão social e a origem (canal → origem da empresa). Ao cadastrar, chama
   `POST /vendas/leads/{id}/acoes/converter`: o lead fica Ganho e ligado à empresa, e a pessoa entra como
   contato focal. Publica `LeadConvertido` (canal e campanha), para relatórios de retorno por campanha.

Responsável: os usuários moram no Auth Server, então o lead guarda id e nome. A lista de nomes vem de
`GET /api/v1/usuarios/time` (Auth Server, qualquer pessoa do time lê; o resto de `/usuarios` continua só do
administrador).

## Captura automática

A página pública de captura (Smart Cloud `/conhecer`), com UTM, rodízio e alerta, está em
[captura-de-leads.md](captura-de-leads.md). Os webhooks das plataformas são a fase 2.

A porta: `vendas.CapturaDeLeads.registrar(LeadCapturado)` cria o lead em Novo com
`capturado = true` e não duplica quando o mesmo `canal` + `idExterno` chega de novo (índice único). Falta o
adaptador de cada plataforma:

- **Meta Lead Ads** (Facebook e Instagram): webhook `leadgen` da página, buscar o lead na Graph API com o
  token da integração e chamar a porta com `idExterno = leadgen_id` e a campanha/formulário.
- **LinkedIn Lead Gen Forms**: webhook de lead do LinkedIn Marketing API (ou sincronização periódica).
- **n8n**: um endpoint de entrada autenticado por client_credentials (o formulário do site já usa a página pública).

O webhook precisa de rota pública (sem sessão do BFF) com validação de assinatura; fica para quando as
campanhas começarem, junto com os segredos em Configurações › Integrações.

## Pendências conscientes

- Ganho não muda o estágio da empresa: ela nasce em LEAD no ciclo de vida do cliente (Clientes), como
  qualquer empresa nova.
- Lembretes de tarefa (WhatsApp, Slack, Teams) e agenda ficam com os módulos de alertas e agenda.
- Painel inicial ainda não mostra números de vendas (fica para o estudo de dashboards).
