create schema if not exists catalogo;
grant usage on schema catalogo to ${appUser};

-- Serviços que a Performa oferece (Configurações > Serviços e preços). Só o time Performa enxerga.
create table catalogo.servico (
    id                uuid          primary key,
    codigo            varchar(60)   not null unique,
    nome              varchar(150)  not null,
    descricao         varchar(500),
    cobranca          varchar(20)   not null check (cobranca in ('MENSAL', 'POR_USUARIO')),
    valor_mensal      numeric(14,2) not null check (valor_mensal >= 0),
    valor_implantacao numeric(14,2) not null default 0 check (valor_implantacao >= 0),
    ativo             boolean       not null default true,
    ordem             integer       not null default 0,
    criado_em         timestamptz   not null,
    atualizado_em     timestamptz   not null,
    atualizado_por    varchar(64)   not null,
    versao            bigint        not null default 0
);

grant select, insert, update on catalogo.servico to ${appUser};

alter table catalogo.servico enable row level security;
alter table catalogo.servico force row level security;
create policy servico_operador on catalogo.servico
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');
