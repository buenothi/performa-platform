-- Configurações > Integrações (Asaas, Clicksign, WhatsApp oficial, Evolution). Segredos chegam cifrados pela
-- aplicação (AES-GCM, chave PERFORMA_CHAVE_SEGREDOS): o banco nunca vê o valor em claro.
create table configuracoes.integracao (
    tipo           varchar(30) primary key,
    ativa          boolean     not null default false,
    ambiente       varchar(20) not null,
    versao         bigint      not null default 0,
    atualizado_em  timestamptz not null,
    atualizado_por varchar(64) not null
);

create table configuracoes.integracao_valor (
    tipo    varchar(30) not null references configuracoes.integracao (tipo),
    nome    varchar(60) not null,
    valor   text        not null,
    segredo boolean     not null,
    primary key (tipo, nome)
);

grant select, insert, update on configuracoes.integracao to ${appUser};
grant select, insert, update, delete on configuracoes.integracao_valor to ${appUser};

-- Só o time Performa. Jobs sem tenant (ex.: cobrança agendada) rodam como OPERADOR.
alter table configuracoes.integracao enable row level security;
alter table configuracoes.integracao force row level security;
create policy integracao_operador on configuracoes.integracao
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');

alter table configuracoes.integracao_valor enable row level security;
alter table configuracoes.integracao_valor force row level security;
create policy integracao_valor_operador on configuracoes.integracao_valor
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');
