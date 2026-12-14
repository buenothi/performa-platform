create schema if not exists telefonia;
grant usage on schema telefonia to ${appUser};

-- Ramal de cada pessoa do time na central em nuvem (softphone do Service Manager). usuario_id = sub do token
-- (usuário do Auth Server). A senha SIP chega cifrada pela aplicação (AES-GCM, PERFORMA_CHAVE_SEGREDOS).
create table telefonia.ramal (
    usuario_id     varchar(64)  primary key,
    numero         varchar(10)  not null unique,
    usuario_sip    varchar(64)  not null,
    nome_exibicao  varchar(60),
    senha_cifrada  text,
    ativo          boolean      not null default false,
    criado_em      timestamptz  not null,
    atualizado_em  timestamptz  not null,
    atualizado_por varchar(64)  not null,
    versao         bigint       not null default 0,
    check (not ativo or senha_cifrada is not null)
);

grant select, insert, update, delete on telefonia.ramal to ${appUser};

alter table telefonia.ramal enable row level security;
alter table telefonia.ramal force row level security;
create policy ramal_operador on telefonia.ramal
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');
