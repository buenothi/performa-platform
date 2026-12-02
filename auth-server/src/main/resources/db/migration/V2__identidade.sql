-- Identidade da plataforma Performa: tenants, usuários e associações (usuário x tenant x papéis).
-- O id do tenant CLIENTE é o mesmo id da empresa no módulo Clientes da Core API.

create schema if not exists identidade;

create table identidade.tenant (
    id        uuid         primary key,
    slug      varchar(80)  not null unique,
    nome      varchar(200) not null,
    tipo      varchar(20)  not null check (tipo in ('OPERADOR', 'CLIENTE')),
    criado_em timestamptz  not null default now()
);

-- Só pode existir um tenant operador (a Performa).
create unique index ux_tenant_operador on identidade.tenant (tipo) where tipo = 'OPERADOR';

create table identidade.usuario (
    id            uuid         primary key,
    email         varchar(320) not null unique,
    nome          varchar(200) not null,
    senha_hash    varchar(500),            -- nulo para quem só entra por provedor federado
    ativo         boolean      not null default true,
    mfa_exigido   boolean      not null default false,
    criado_em     timestamptz  not null default now(),
    atualizado_em timestamptz  not null default now(),
    constraint ck_usuario_email_minusculo check (email = lower(email))
);

create table identidade.associacao (
    usuario_id uuid        not null references identidade.usuario (id),
    tenant_id  uuid        not null references identidade.tenant (id),
    papeis     text[]      not null,
    criado_em  timestamptz not null default now(),
    primary key (usuario_id, tenant_id)
);

-- Login federado (ADR-011): provedores configurados e vínculos usuário x identidade externa.
create table identidade.provedor_identidade (
    id               uuid         primary key,
    tipo             varchar(30)  not null check (tipo in ('ENTRA_ID', 'MICROSOFT', 'GOOGLE', 'FACEBOOK')),
    client_id        varchar(200) not null,
    segredo_ref      varchar(200) not null, -- referência ao cofre, nunca o segredo
    tenant_id        uuid references identidade.tenant (id), -- nulo = disponível para todos
    entra_tenant_id  varchar(64),
    dominios         text[]       not null default '{}',
    obrigatorio      boolean      not null default false,
    ativo            boolean      not null default true
);

create table identidade.identidade_federada (
    usuario_id      uuid         not null references identidade.usuario (id),
    provedor        varchar(30)  not null,
    subject         varchar(255) not null,
    email           varchar(320),
    vinculado_em    timestamptz  not null default now(),
    ultimo_login_em timestamptz,
    primary key (provedor, subject)
);

create index ix_identidade_federada_usuario on identidade.identidade_federada (usuario_id);
