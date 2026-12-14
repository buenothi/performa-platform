create schema if not exists vendas;
grant usage on schema vendas to ${appUser};

-- Funil de vendas do time Performa: quem ainda não é cliente. Ao ser ganho, o lead vira empresa (clientes.empresa)
-- e guarda o empresa_id. Só o time Performa (OPERADOR) enxerga.
create table vendas.lead (
    id                uuid          primary key,
    nome              varchar(200)  not null,
    empresa           varchar(200),
    documento         varchar(14),
    cargo             varchar(100),
    email             varchar(200),
    telefone          varchar(13),
    whatsapp          varchar(13),
    canal             varchar(20)   not null,
    campanha          varchar(150),
    -- Captura automática (Meta Lead Ads, LinkedIn Lead Gen, formulário do site): id do lead na plataforma de origem,
    -- para não duplicar quando o webhook chega de novo.
    id_externo        varchar(100),
    valor_estimado    numeric(14,2) check (valor_estimado >= 0),
    observacoes       varchar(2000),
    estagio           varchar(20)   not null,
    estagio_desde     timestamptz   not null,
    motivo_perda      varchar(1000),
    responsavel_id    varchar(64),
    responsavel_nome  varchar(200),
    empresa_id        uuid          references clientes.empresa (id),
    criado_em         timestamptz   not null,
    criado_por        varchar(64)   not null,
    atualizado_em     timestamptz   not null,
    atualizado_por    varchar(64)   not null,
    versao            bigint        not null default 0,
    constraint ck_lead_canal check (canal in ('FACEBOOK', 'INSTAGRAM', 'LINKEDIN', 'WHATSAPP', 'GOOGLE', 'SITE',
        'INDICACAO', 'EVENTO', 'PROSPECCAO', 'OUTRO')),
    constraint ck_lead_estagio check (estagio in ('NOVO', 'EM_CONTATO', 'QUALIFICADO', 'PROPOSTA', 'NEGOCIACAO',
        'GANHO', 'PERDIDO')),
    constraint ck_lead_perda check (estagio <> 'PERDIDO' or motivo_perda is not null)
);

create unique index ux_lead_externo on vendas.lead (canal, id_externo) where id_externo is not null;
create index ix_lead_estagio on vendas.lead (estagio, atualizado_em desc);

-- Tarefas de prospecção e follow-up (ligar, mandar mensagem, reunião), com prazo e responsável.
create table vendas.tarefa (
    id                uuid          primary key,
    lead_id           uuid          not null references vendas.lead (id) on delete cascade,
    tipo              varchar(20)   not null check (tipo in ('LIGACAO', 'WHATSAPP', 'EMAIL', 'REUNIAO', 'MENSAGEM_REDE', 'OUTRO')),
    titulo            varchar(200)  not null,
    vence_em          timestamptz   not null,
    responsavel_id    varchar(64),
    responsavel_nome  varchar(200),
    concluida_em      timestamptz,
    concluida_por     varchar(64),
    criado_em         timestamptz   not null,
    criado_por        varchar(64)   not null,
    versao            bigint        not null default 0
);

create index ix_tarefa_aberta on vendas.tarefa (vence_em) where concluida_em is null;
create index ix_tarefa_lead on vendas.tarefa (lead_id, vence_em);

-- Linha do tempo do lead: o que o time registrou (nota, ligação, mensagem) e o que o sistema anotou
-- (mudança de estágio, tarefa concluída, conversão).
create table vendas.interacao (
    id          uuid          primary key,
    lead_id     uuid          not null references vendas.lead (id) on delete cascade,
    tipo        varchar(20)   not null check (tipo in ('NOTA', 'LIGACAO', 'WHATSAPP', 'EMAIL', 'REUNIAO', 'MENSAGEM_REDE',
        'ESTAGIO', 'TAREFA_CONCLUIDA', 'CONVERSAO', 'CRIACAO')),
    descricao   varchar(4000) not null,
    autor_id    varchar(64)   not null,
    autor_nome  varchar(200),
    em          timestamptz   not null
);

create index ix_interacao_lead on vendas.interacao (lead_id, em desc);

grant select, insert, update on vendas.lead to ${appUser};
grant select, insert, update, delete on vendas.tarefa to ${appUser};
grant select, insert on vendas.interacao to ${appUser};

alter table vendas.lead enable row level security;
alter table vendas.lead force row level security;
create policy lead_operador on vendas.lead
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');

alter table vendas.tarefa enable row level security;
alter table vendas.tarefa force row level security;
create policy tarefa_operador on vendas.tarefa
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');

alter table vendas.interacao enable row level security;
alter table vendas.interacao force row level security;
create policy interacao_operador on vendas.interacao
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');
