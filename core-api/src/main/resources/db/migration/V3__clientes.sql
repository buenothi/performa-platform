create schema if not exists clientes;

create table clientes.empresa (
    id             uuid         primary key,
    tenant_id      uuid         not null,
    tipo_pessoa    varchar(2)   not null check (tipo_pessoa in ('PJ', 'PF')),
    documento      varchar(14)  not null unique,
    razao_social   varchar(200) not null,
    nome_fantasia  varchar(200),
    segmento       varchar(20),
    qtd_usuarios   integer      check (qtd_usuarios >= 0),
    estagio        varchar(20)  not null,
    criado_em      timestamptz  not null,
    criado_por     varchar(64)  not null,
    atualizado_em  timestamptz  not null,
    atualizado_por varchar(64)  not null,
    versao         bigint       not null default 0,
    constraint ck_empresa_tenant check (tenant_id = id)
);

create index ix_empresa_estagio on clientes.empresa (estagio, razao_social);

-- Isolamento por tenant no banco (ADR-005). O time Performa (OPERADOR) vê todos; cada cliente só a própria empresa.
alter table clientes.empresa enable row level security;
alter table clientes.empresa force row level security;

create policy empresa_isolamento on clientes.empresa
    using (
        current_setting('app.tenant_type', true) = 'OPERADOR'
        or tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid
    )
    with check (
        current_setting('app.tenant_type', true) = 'OPERADOR'
        or tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid
    );

grant usage on schema clientes to ${appUser};
grant select, insert, update on clientes.empresa to ${appUser};
