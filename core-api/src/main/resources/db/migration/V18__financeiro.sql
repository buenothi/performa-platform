create schema if not exists financeiro;
grant usage on schema financeiro to ${appUser};

-- Plano de contas da Performa (escrituração própria, não dos clientes). Grupos de primeiro nível fixos:
-- 1 Ativo, 2 Passivo (com o Patrimônio Líquido em 2.3), 3 Receitas e 4 Custos e despesas. O resto o time cria.
-- Só contas analíticas recebem lançamentos; as sintéticas somam as filhas nos relatórios.
create table financeiro.conta (
    id               uuid          primary key default gen_random_uuid(),
    codigo           varchar(30)   not null unique,
    nome             varchar(150)  not null,
    grupo            varchar(20)   not null check (grupo in ('ATIVO', 'PASSIVO', 'PATRIMONIO_LIQUIDO', 'RECEITA', 'DESPESA')),
    tipo             varchar(10)   not null check (tipo in ('SINTETICA', 'ANALITICA')),
    natureza         varchar(8)    not null check (natureza in ('DEVEDORA', 'CREDORA')),
    conta_pai_id     uuid          references financeiro.conta (id),
    -- Papel que a automação usa (clientes a receber, receita de mensalidades, banco da cobrança...). Único.
    papel            varchar(30)   unique,
    -- Caixa, bancos e aplicações de liquidez imediata: o que entra no livro-caixa e no fluxo de caixa.
    disponibilidade  boolean       not null default false,
    -- Linha da DRE e atividade do fluxo de caixa; nulo herda da conta-pai.
    classe_dre       varchar(25)   check (classe_dre in ('RECEITA_BRUTA', 'DEDUCAO', 'CUSTO', 'DESPESA_OPERACIONAL',
        'OUTRAS_RECEITAS', 'OUTRAS_DESPESAS', 'RECEITA_FINANCEIRA', 'DESPESA_FINANCEIRA', 'TRIBUTOS_SOBRE_LUCRO')),
    atividade_fluxo  varchar(15)   check (atividade_fluxo in ('OPERACIONAL', 'INVESTIMENTO', 'FINANCIAMENTO')),
    descricao        varchar(500),
    ativa            boolean       not null default true,
    criado_em        timestamptz   not null default now(),
    criado_por       varchar(64)   not null default 'sistema',
    atualizado_em    timestamptz   not null default now(),
    atualizado_por   varchar(64)   not null default 'sistema',
    versao           bigint        not null default 0,
    constraint ck_conta_codigo check (codigo ~ '^[0-9]+(\.[0-9]+)*$')
);

create index ix_conta_pai on financeiro.conta (conta_pai_id);

-- Plano inicial: empresa de serviços de tecnologia (Simples Nacional ou Lucro Presumido), na estrutura da Lei 6.404
-- (art. 178) e da ITG 1000. O time pode renomear, desativar e criar contas livremente.
insert into financeiro.conta (codigo, nome, grupo, tipo, natureza, papel, disponibilidade, classe_dre, atividade_fluxo)
values
    ('1',          'Ativo',                                          'ATIVO', 'SINTETICA', 'DEVEDORA', null, false, null, 'OPERACIONAL'),
    ('1.1',        'Ativo circulante',                               'ATIVO', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('1.1.1',      'Disponibilidades',                               'ATIVO', 'SINTETICA', 'DEVEDORA', null, true,  null, null),
    ('1.1.1.01',   'Caixa',                                          'ATIVO', 'ANALITICA', 'DEVEDORA', 'CAIXA', true, null, null),
    ('1.1.1.02',   'Bancos conta movimento',                         'ATIVO', 'ANALITICA', 'DEVEDORA', 'BANCO_PADRAO', true, null, null),
    ('1.1.1.03',   'Conta de cobrança (Asaas)',                      'ATIVO', 'ANALITICA', 'DEVEDORA', 'BANCO_COBRANCA', true, null, null),
    ('1.1.1.04',   'Aplicações de liquidez imediata',                'ATIVO', 'ANALITICA', 'DEVEDORA', null, true, null, null),
    ('1.1.2',      'Créditos',                                       'ATIVO', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('1.1.2.01',   'Clientes a receber',                             'ATIVO', 'ANALITICA', 'DEVEDORA', 'CLIENTES', false, null, null),
    ('1.1.2.02',   '(-) Perdas estimadas com créditos',              'ATIVO', 'ANALITICA', 'CREDORA',  null, false, null, null),
    ('1.1.2.03',   'Adiantamentos a fornecedores',                   'ATIVO', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('1.1.2.04',   'Tributos a recuperar',                           'ATIVO', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('1.1.3',      'Despesas antecipadas',                           'ATIVO', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('1.1.3.01',   'Despesas pagas antecipadamente',                 'ATIVO', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('1.2',        'Ativo não circulante',                           'ATIVO', 'SINTETICA', 'DEVEDORA', null, false, null, 'INVESTIMENTO'),
    ('1.2.1',      'Realizável a longo prazo',                       'ATIVO', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('1.2.1.01',   'Depósitos e cauções',                            'ATIVO', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('1.2.2',      'Investimentos',                                  'ATIVO', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('1.2.2.01',   'Participações societárias',                      'ATIVO', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('1.2.3',      'Imobilizado',                                    'ATIVO', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('1.2.3.01',   'Computadores e periféricos',                     'ATIVO', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('1.2.3.02',   'Móveis e utensílios',                            'ATIVO', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('1.2.3.03',   '(-) Depreciação acumulada',                      'ATIVO', 'ANALITICA', 'CREDORA',  null, false, null, null),
    ('1.2.4',      'Intangível',                                     'ATIVO', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('1.2.4.01',   'Softwares e licenças de uso',                    'ATIVO', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('1.2.4.02',   '(-) Amortização acumulada',                      'ATIVO', 'ANALITICA', 'CREDORA',  null, false, null, null),

    ('2',          'Passivo',                                        'PASSIVO', 'SINTETICA', 'CREDORA', null, false, null, 'OPERACIONAL'),
    ('2.1',        'Passivo circulante',                             'PASSIVO', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('2.1.1',      'Fornecedores',                                   'PASSIVO', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('2.1.1.01',   'Fornecedores a pagar',                           'PASSIVO', 'ANALITICA', 'CREDORA', 'FORNECEDORES', false, null, null),
    ('2.1.2',      'Obrigações trabalhistas',                        'PASSIVO', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('2.1.2.01',   'Salários a pagar',                               'PASSIVO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.1.2.02',   'Pró-labore a pagar',                             'PASSIVO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.1.2.03',   'INSS a recolher',                                'PASSIVO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.1.2.04',   'FGTS a recolher',                                'PASSIVO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.1.3',      'Obrigações tributárias',                         'PASSIVO', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('2.1.3.01',   'Simples Nacional a recolher',                    'PASSIVO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.1.3.02',   'ISS a recolher',                                 'PASSIVO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.1.3.03',   'Tributos retidos a recolher',                    'PASSIVO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.1.4',      'Empréstimos e financiamentos',                   'PASSIVO', 'SINTETICA', 'CREDORA', null, false, null, 'FINANCIAMENTO'),
    ('2.1.4.01',   'Empréstimos bancários',                          'PASSIVO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.1.5',      'Outras obrigações',                              'PASSIVO', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('2.1.5.01',   'Adiantamentos de clientes',                      'PASSIVO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.2',        'Passivo não circulante',                         'PASSIVO', 'SINTETICA', 'CREDORA', null, false, null, 'FINANCIAMENTO'),
    ('2.2.1',      'Empréstimos e financiamentos de longo prazo',    'PASSIVO', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('2.2.1.01',   'Empréstimos bancários de longo prazo',           'PASSIVO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.3',        'Patrimônio líquido',                             'PATRIMONIO_LIQUIDO', 'SINTETICA', 'CREDORA', null, false, null, 'FINANCIAMENTO'),
    ('2.3.1',      'Capital social',                                 'PATRIMONIO_LIQUIDO', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('2.3.1.01',   'Capital subscrito',                              'PATRIMONIO_LIQUIDO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.3.1.02',   '(-) Capital a integralizar',                     'PATRIMONIO_LIQUIDO', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('2.3.2',      'Reservas',                                       'PATRIMONIO_LIQUIDO', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('2.3.2.01',   'Reservas de lucros',                             'PATRIMONIO_LIQUIDO', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('2.3.3',      'Lucros ou prejuízos acumulados',                 'PATRIMONIO_LIQUIDO', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('2.3.3.01',   'Lucros ou prejuízos acumulados',                 'PATRIMONIO_LIQUIDO', 'ANALITICA', 'CREDORA', 'LUCROS_ACUMULADOS', false, null, null),
    ('2.3.3.02',   '(-) Lucros distribuídos',                        'PATRIMONIO_LIQUIDO', 'ANALITICA', 'DEVEDORA', null, false, null, null),

    ('3',          'Receitas',                                       'RECEITA', 'SINTETICA', 'CREDORA', null, false, 'OUTRAS_RECEITAS', 'OPERACIONAL'),
    ('3.1',        'Receita operacional bruta',                      'RECEITA', 'SINTETICA', 'CREDORA', null, false, 'RECEITA_BRUTA', null),
    ('3.1.1',      'Receita de serviços',                            'RECEITA', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('3.1.1.01',   'Mensalidades de serviços em nuvem',              'RECEITA', 'ANALITICA', 'CREDORA', 'RECEITA_MENSALIDADE', false, null, null),
    ('3.1.1.02',   'Implantação e projetos',                         'RECEITA', 'ANALITICA', 'CREDORA', 'RECEITA_IMPLANTACAO', false, null, null),
    ('3.1.1.03',   'Outros serviços',                                'RECEITA', 'ANALITICA', 'CREDORA', 'RECEITA_AVULSA', false, null, null),
    ('3.2',        '(-) Deduções da receita bruta',                  'RECEITA', 'SINTETICA', 'DEVEDORA', null, false, 'DEDUCAO', null),
    ('3.2.1',      'Tributos, cancelamentos e descontos',            'RECEITA', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('3.2.1.01',   'Simples Nacional e ISS sobre serviços',          'RECEITA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('3.2.1.02',   'Descontos concedidos',                           'RECEITA', 'ANALITICA', 'DEVEDORA', 'DESCONTOS', false, null, null),
    ('3.3',        'Receitas financeiras',                           'RECEITA', 'SINTETICA', 'CREDORA', null, false, 'RECEITA_FINANCEIRA', null),
    ('3.3.1',      'Juros, multas e rendimentos',                    'RECEITA', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('3.3.1.01',   'Juros e multas recebidos de clientes',           'RECEITA', 'ANALITICA', 'CREDORA', 'JUROS_RECEBIDOS', false, null, null),
    ('3.3.1.02',   'Rendimentos de aplicações',                      'RECEITA', 'ANALITICA', 'CREDORA', null, false, null, null),
    ('3.4',        'Outras receitas',                                'RECEITA', 'SINTETICA', 'CREDORA', null, false, 'OUTRAS_RECEITAS', null),
    ('3.4.1',      'Outras receitas',                                'RECEITA', 'SINTETICA', 'CREDORA', null, false, null, null),
    ('3.4.1.01',   'Receitas diversas',                              'RECEITA', 'ANALITICA', 'CREDORA', null, false, null, null),

    ('4',          'Custos e despesas',                              'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, 'DESPESA_OPERACIONAL', 'OPERACIONAL'),
    ('4.1',        'Custos dos serviços prestados',                  'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, 'CUSTO', null),
    ('4.1.1',      'Infraestrutura',                                 'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('4.1.1.01',   'Nuvem e servidores',                             'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.1.1.02',   'Licenças de software para clientes',             'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.1.1.03',   'Telefonia e APIs de mensagens',                  'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.1.2',      'Mão de obra técnica',                            'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('4.1.2.01',   'Serviços técnicos de terceiros',                 'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2',        'Despesas operacionais',                          'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, 'DESPESA_OPERACIONAL', null),
    ('4.2.1',      'Despesas administrativas',                       'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('4.2.1.01',   'Salários e encargos',                            'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2.1.02',   'Pró-labore',                                     'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2.1.03',   'Aluguel e condomínio',                           'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2.1.04',   'Energia, internet e telefone',                   'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2.1.05',   'Contabilidade e serviços profissionais',         'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2.1.06',   'Softwares e assinaturas internas',               'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2.1.07',   'Material de escritório',                         'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2.1.08',   'Depreciação e amortização',                      'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2.2',      'Despesas comerciais',                            'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('4.2.2.01',   'Marketing e anúncios',                           'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2.2.02',   'Comissões sobre vendas',                         'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2.2.03',   'Perdas com clientes',                            'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.2.3',      'Despesas tributárias',                           'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('4.2.3.01',   'Taxas e contribuições',                          'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.3',        'Despesas financeiras',                           'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, 'DESPESA_FINANCEIRA', null),
    ('4.3.1',      'Despesas financeiras',                           'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('4.3.1.01',   'Tarifas bancárias e de cobrança',                'DESPESA', 'ANALITICA', 'DEVEDORA', 'TARIFAS', false, null, null),
    ('4.3.1.02',   'Juros e multas pagos',                           'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.4',        'Outras despesas',                                'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, 'OUTRAS_DESPESAS', null),
    ('4.4.1',      'Outras despesas',                                'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('4.4.1.01',   'Despesas diversas',                              'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.5',        'Tributos sobre o lucro',                         'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, 'TRIBUTOS_SOBRE_LUCRO', null),
    ('4.5.1',      'IRPJ e CSLL',                                    'DESPESA', 'SINTETICA', 'DEVEDORA', null, false, null, null),
    ('4.5.1.01',   'IRPJ',                                           'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null),
    ('4.5.1.02',   'CSLL',                                           'DESPESA', 'ANALITICA', 'DEVEDORA', null, false, null, null);

update financeiro.conta c
   set conta_pai_id = p.id
  from financeiro.conta p
 where p.codigo = regexp_replace(c.codigo, '\.[0-9]+$', '')
   and c.codigo like '%.%';

-- Lançamento contábil em partidas dobradas (ITG 2000): ordem cronológica e sem rasura. Não se altera nem se apaga;
-- corrige-se por estorno, que é outro lançamento com as partidas invertidas.
create sequence financeiro.numero_lancamento;

create table financeiro.lancamento (
    id             uuid          primary key,
    numero         bigint        not null unique default nextval('financeiro.numero_lancamento'),
    data           date          not null,
    historico      varchar(500)  not null,
    documento      varchar(60),
    origem         varchar(20)   not null check (origem in ('MANUAL', 'FATURAMENTO', 'RECEBIMENTO', 'DESPESA', 'PAGAMENTO',
        'ESTORNO')),
    origem_id      uuid,
    estorno_de     uuid          references financeiro.lancamento (id),
    estornado_por  uuid          references financeiro.lancamento (id),
    criado_em      timestamptz   not null,
    criado_por     varchar(64)   not null
);

create index ix_lancamento_data on financeiro.lancamento (data, numero);
create index ix_lancamento_origem on financeiro.lancamento (origem_id) where origem_id is not null;

create table financeiro.partida (
    lancamento_id  uuid          not null references financeiro.lancamento (id),
    ordem          integer       not null,
    conta_id       uuid          not null references financeiro.conta (id),
    tipo           char(1)       not null check (tipo in ('D', 'C')),
    valor          numeric(14,2) not null check (valor > 0),
    primary key (lancamento_id, ordem)
);

create index ix_partida_conta on financeiro.partida (conta_id);

-- Garantia no banco, além do domínio: no fim da transação, débitos = créditos em todo lançamento tocado.
create function financeiro.conferir_partidas() returns trigger language plpgsql as $$
declare
    diferenca numeric;
begin
    select coalesce(sum(case when tipo = 'D' then valor else -valor end), 0)
      into diferenca
      from financeiro.partida
     where lancamento_id = new.lancamento_id;
    if diferenca <> 0 then
        raise exception 'Lançamento % com débitos diferentes dos créditos (diferença %)', new.lancamento_id, diferenca;
    end if;
    return null;
end;
$$;

create constraint trigger tg_partidas_balanceadas
    after insert on financeiro.partida
    deferrable initially deferred
    for each row execute function financeiro.conferir_partidas();

-- Regras do faturamento automático (uma linha só).
create table financeiro.configuracao (
    id                 integer       primary key check (id = 1),
    dia_vencimento     integer       not null check (dia_vencimento between 1 and 28),
    antecedencia_dias  integer       not null check (antecedencia_dias between 0 and 30),
    forma_pagamento    varchar(10)   not null check (forma_pagamento in ('BOLETO', 'PIX', 'CARTAO', 'INDEFINIDA')),
    multa_percentual   numeric(5,2)  not null check (multa_percentual between 0 and 2),
    juros_mensal       numeric(5,2)  not null check (juros_mensal between 0 and 1),
    faturar_desde      date          not null,
    envio_automatico   boolean       not null,
    atualizado_em      timestamptz   not null,
    atualizado_por     varchar(64)   not null,
    versao             bigint        not null default 0
);

-- Multa de 2% e juros de 1% ao mês são os tetos do Código de Defesa do Consumidor (art. 52) e o costume no B2B.
insert into financeiro.configuracao values (1, 10, 10, 'INDEFINIDA', 2.00, 1.00, date_trunc('month', now())::date, true,
    now(), 'sistema', 0);

-- Receitas: títulos a receber. Os de contrato nascem do faturamento automático (um por contrato, tipo e competência).
create table financeiro.cobranca (
    id                     uuid          primary key,
    empresa_id             uuid          not null references clientes.empresa (id),
    contrato_id            uuid,
    contrato_numero        varchar(20),
    tipo                   varchar(12)   not null check (tipo in ('MENSALIDADE', 'IMPLANTACAO', 'AVULSA')),
    competencia            date          not null,
    descricao              varchar(300)  not null,
    valor                  numeric(14,2) not null check (valor > 0),
    vencimento             date          not null,
    status                 varchar(10)   not null check (status in ('PENDENTE', 'VENCIDA', 'RECEBIDA', 'CANCELADA')),
    forma_pagamento        varchar(10)   not null,
    gateway                varchar(10)   not null check (gateway in ('MANUAL', 'ASAAS')),
    id_externo             varchar(60),
    link_pagamento         varchar(500),
    enviada_em             timestamptz,
    erro_envio             varchar(500),
    recebida_em            date,
    valor_recebido         numeric(14,2),
    tarifa                 numeric(14,2),
    motivo_cancelamento    varchar(500),
    lancamento_emissao_id  uuid          references financeiro.lancamento (id),
    lancamento_baixa_id    uuid          references financeiro.lancamento (id),
    criado_em              timestamptz   not null,
    criado_por             varchar(64)   not null,
    atualizado_em          timestamptz   not null,
    atualizado_por         varchar(64)   not null,
    versao                 bigint        not null default 0
);

create unique index ux_cobranca_contrato on financeiro.cobranca (contrato_id, tipo, competencia)
    where contrato_id is not null;
create unique index ux_cobranca_externa on financeiro.cobranca (gateway, id_externo) where id_externo is not null;
create index ix_cobranca_status on financeiro.cobranca (status, vencimento);
create index ix_cobranca_empresa on financeiro.cobranca (empresa_id, vencimento desc);

-- Cliente já cadastrado no banco de cobrança (o Asaas pede um customer por pagador).
create table financeiro.cliente_gateway (
    empresa_id  uuid         not null references clientes.empresa (id),
    gateway     varchar(10)  not null,
    id_externo  varchar(60)  not null,
    primary key (empresa_id, gateway)
);

-- Despesas: contas a pagar. Ao registrar, a despesa (ou o bem, se a conta for do ativo) vai a débito e Fornecedores
-- a crédito; ao pagar, Fornecedores a débito e o banco a crédito.
create table financeiro.despesa (
    id                         uuid          primary key,
    descricao                  varchar(300)  not null,
    fornecedor                 varchar(200),
    documento                  varchar(60),
    conta_id                   uuid          not null references financeiro.conta (id),
    competencia                date          not null,
    vencimento                 date          not null,
    valor                      numeric(14,2) not null check (valor > 0),
    status                     varchar(10)   not null check (status in ('PENDENTE', 'PAGA', 'CANCELADA')),
    paga_em                    date,
    conta_pagamento_id         uuid          references financeiro.conta (id),
    observacoes                varchar(1000),
    lancamento_registro_id     uuid          references financeiro.lancamento (id),
    lancamento_pagamento_id    uuid          references financeiro.lancamento (id),
    criado_em                  timestamptz   not null,
    criado_por                 varchar(64)   not null,
    atualizado_em              timestamptz   not null,
    atualizado_por             varchar(64)   not null,
    versao                     bigint        not null default 0
);

create index ix_despesa_status on financeiro.despesa (status, vencimento);

grant select, insert, update, delete on financeiro.conta to ${appUser};
grant select, insert on financeiro.lancamento to ${appUser};
grant update (estornado_por) on financeiro.lancamento to ${appUser};
grant usage on sequence financeiro.numero_lancamento to ${appUser};
grant select, insert on financeiro.partida to ${appUser};
grant select, update on financeiro.configuracao to ${appUser};
grant select, insert, update on financeiro.cobranca to ${appUser};
grant select, insert, update on financeiro.cliente_gateway to ${appUser};
grant select, insert, update on financeiro.despesa to ${appUser};

-- A escrituração é da Performa: só o time (OPERADOR) enxerga.
do $$
declare
    tabela text;
begin
    foreach tabela in array array['conta', 'lancamento', 'partida', 'configuracao', 'cobranca', 'cliente_gateway', 'despesa']
    loop
        execute format('alter table financeiro.%I enable row level security', tabela);
        execute format('alter table financeiro.%I force row level security', tabela);
        execute format($p$create policy %I on financeiro.%I
            using (current_setting('app.tenant_type', true) = 'OPERADOR')
            with check (current_setting('app.tenant_type', true) = 'OPERADOR')$p$, tabela || '_operador', tabela);
    end loop;
end;
$$;
