-- Financeiro, segunda parte: NFS-e (pelo Asaas, na Prefeitura de São Paulo ou no Emissor Nacional), encerramento do
-- exercício com bloqueio de período, baixa parcial, perda com inadimplente e a visão do cliente no Smart Cloud.

-- Origens novas: perda com cliente inadimplente e encerramento do exercício (apuração do resultado).
alter table financeiro.lancamento drop constraint lancamento_origem_check;
alter table financeiro.lancamento add constraint lancamento_origem_check check (origem in ('MANUAL', 'FATURAMENTO',
    'RECEBIMENTO', 'DESPESA', 'PAGAMENTO', 'ESTORNO', 'PERDA', 'ENCERRAMENTO'));

-- Período fechado: nenhum lançamento com data até aqui (encerramento do exercício ou fechamento do mês).
alter table financeiro.configuracao add column bloqueado_ate date;
grant update (bloqueado_ate) on financeiro.configuracao to ${appUser};

create function financeiro.conferir_periodo() returns trigger language plpgsql as $$
declare
    limite date;
begin
    select bloqueado_ate into limite from financeiro.configuracao where id = 1;
    if limite is not null and new.data <= limite then
        raise exception 'Período fechado até %: lançamento com data % recusado', limite, new.data;
    end if;
    return new;
end;
$$;

create trigger tg_periodo_aberto
    before insert on financeiro.lancamento
    for each row execute function financeiro.conferir_periodo();

-- Cobrança: baixa parcial (o que já entrou do principal) e perda com inadimplente.
alter table financeiro.cobranca add column valor_baixado numeric(14,2) not null default 0;
alter table financeiro.cobranca drop constraint cobranca_status_check;
alter table financeiro.cobranca add constraint cobranca_status_check
    check (status in ('PENDENTE', 'VENCIDA', 'RECEBIDA', 'CANCELADA', 'PERDIDA'));

-- Contas novas da automação: tributos sobre a receita (provisão na nota), a recolher e perdas com clientes.
update financeiro.conta set papel = 'TRIBUTOS_SOBRE_RECEITA' where codigo = '3.2.1.01' and papel is null;
update financeiro.conta set papel = 'TRIBUTOS_A_RECOLHER' where codigo = '2.1.3.01' and papel is null;
update financeiro.conta set papel = 'PERDAS_COM_CLIENTES' where codigo = '4.2.2.03' and papel is null;

-- Exercícios encerrados (ou reabertos). O encerramento zera receitas e despesas contra lucros acumulados.
create table financeiro.exercicio (
    ano                integer       primary key,
    status             varchar(10)   not null check (status in ('ENCERRADO', 'REABERTO')),
    resultado          numeric(14,2) not null,
    lancamento_id      uuid          references financeiro.lancamento (id),
    encerrado_em       timestamptz   not null,
    encerrado_por      varchar(64)   not null,
    reaberto_em        timestamptz,
    reaberto_por       varchar(64),
    motivo_reabertura  varchar(500)
);

-- Regras da NFS-e (uma linha só). A conta do Asaas define onde a nota sai: Prefeitura de São Paulo (Nota Fiscal
-- Paulistana) ou Emissor Nacional (obrigatório para o Simples Nacional desde 01/11/2026).
create table financeiro.configuracao_nfse (
    id                        integer       primary key check (id = 1),
    ativa                     boolean       not null,
    emitir_quando             varchar(12)   not null check (emitir_quando in ('EMISSAO', 'RECEBIMENTO', 'MANUAL')),
    emitir_desde              date          not null,
    servico_municipal_id      varchar(60),
    servico_municipal_codigo  varchar(30),
    servico_municipal_nome    varchar(300),
    descricao_servico         varchar(1000) not null,
    observacoes               varchar(1000),
    iss                       numeric(5,2)  not null default 0 check (iss between 0 and 5),
    pis                       numeric(5,2)  not null default 0 check (pis between 0 and 100),
    cofins                    numeric(5,2)  not null default 0 check (cofins between 0 and 100),
    csll                      numeric(5,2)  not null default 0 check (csll between 0 and 100),
    ir                        numeric(5,2)  not null default 0 check (ir between 0 and 100),
    inss                      numeric(5,2)  not null default 0 check (inss between 0 and 100),
    nbs_codigo                varchar(20),
    situacao_tributaria       varchar(10),
    classificacao_tributaria  varchar(20),
    indicador_operacao        varchar(10),
    provisionar_tributos      boolean       not null default false,
    aliquota_provisao         numeric(5,2)  not null default 0 check (aliquota_provisao between 0 and 100),
    atualizado_em             timestamptz   not null,
    atualizado_por            varchar(64)   not null,
    versao                    bigint        not null default 0
);

insert into financeiro.configuracao_nfse (id, ativa, emitir_quando, emitir_desde, descricao_servico, atualizado_em,
    atualizado_por)
values (1, false, 'RECEBIMENTO', date_trunc('month', now())::date, '{{descricao}} - competência {{competencia}}', now(),
    'sistema');

-- Notas fiscais de serviço emitidas para as cobranças. Uma nota viva por cobrança (cancelada libera outra).
create table financeiro.nota_fiscal (
    id                      uuid          primary key,
    cobranca_id             uuid          not null references financeiro.cobranca (id),
    empresa_id              uuid          not null references clientes.empresa (id),
    status                  varchar(22)   not null check (status in ('AGENDADA', 'AUTORIZADA', 'ERRO', 'CANCELANDO',
        'CANCELADA')),
    valor                   numeric(14,2) not null check (valor > 0),
    descricao               varchar(1000) not null,
    competencia             date          not null,
    gateway                 varchar(10)   not null,
    id_externo              varchar(60),
    numero                  varchar(30),
    codigo_verificacao      varchar(60),
    pdf_url                 varchar(500),
    xml_url                 varchar(500),
    emitida_em              date,
    erro                    varchar(1000),
    motivo_cancelamento     varchar(500),
    lancamento_tributos_id  uuid          references financeiro.lancamento (id),
    criado_em               timestamptz   not null,
    criado_por              varchar(64)   not null,
    atualizado_em           timestamptz   not null,
    atualizado_por          varchar(64)   not null,
    versao                  bigint        not null default 0
);

create unique index ux_nota_viva on financeiro.nota_fiscal (cobranca_id) where status <> 'CANCELADA';
create unique index ux_nota_externa on financeiro.nota_fiscal (gateway, id_externo) where id_externo is not null;
create index ix_nota_status on financeiro.nota_fiscal (status);
create index ix_nota_empresa on financeiro.nota_fiscal (empresa_id, criado_em desc);

grant select, insert, update on financeiro.exercicio to ${appUser};
grant select, update on financeiro.configuracao_nfse to ${appUser};
grant select, insert, update on financeiro.nota_fiscal to ${appUser};

do $$
declare
    tabela text;
begin
    foreach tabela in array array['exercicio', 'configuracao_nfse', 'nota_fiscal']
    loop
        execute format('alter table financeiro.%I enable row level security', tabela);
        execute format('alter table financeiro.%I force row level security', tabela);
        execute format($p$create policy %I on financeiro.%I
            using (current_setting('app.tenant_type', true) = 'OPERADOR')
            with check (current_setting('app.tenant_type', true) = 'OPERADOR')$p$, tabela || '_operador', tabela);
    end loop;
end;
$$;

-- O cliente (Smart Cloud) só lê as próprias faturas e notas.
create policy cobranca_cliente on financeiro.cobranca for select
    using (current_setting('app.tenant_type', true) = 'CLIENTE'
           and empresa_id = nullif(current_setting('app.tenant_id', true), '')::uuid);
create policy nota_fiscal_cliente on financeiro.nota_fiscal for select
    using (current_setting('app.tenant_type', true) = 'CLIENTE'
           and empresa_id = nullif(current_setting('app.tenant_id', true), '')::uuid);
