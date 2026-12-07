create schema if not exists contatos;

-- Pessoas da empresa cliente. Viram usuário do Smart Cloud só quando convidadas (usuario_id).
-- Exclusão é anonimização (excluido_em): o vínculo com contratos assinados fica.
create table contatos.contato (
    id                            uuid         primary key,
    tenant_id                     uuid         not null,
    empresa_id                    uuid         not null references clientes.empresa (id),
    nome                          varchar(200) not null,
    cpf                           varchar(11),
    email                         varchar(200),
    telefone                      varchar(13),
    whatsapp                      varchar(13),
    cargo                         varchar(100),
    papeis                        varchar(20)[] not null default '{}',
    usuario_id                    varchar(64),
    consentimento_comunicacao_em  timestamptz,
    excluido_em                   timestamptz,
    criado_em                     timestamptz  not null,
    criado_por                    varchar(64)  not null,
    atualizado_em                 timestamptz  not null,
    atualizado_por                varchar(64)  not null,
    versao                        bigint       not null default 0,
    constraint ck_contato_tenant check (tenant_id = empresa_id),
    constraint ck_contato_papeis check (papeis <@ array['FOCAL', 'FINANCEIRO', 'TECNICO', 'SIGNATARIO', 'DECISOR']::varchar(20)[])
);

create index ix_contato_empresa on contatos.contato (empresa_id, nome) where excluido_em is null;

alter table contatos.contato enable row level security;
alter table contatos.contato force row level security;

create policy contato_isolamento on contatos.contato
    using (
        current_setting('app.tenant_type', true) = 'OPERADOR'
        or tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid
    )
    with check (
        current_setting('app.tenant_type', true) = 'OPERADOR'
        or tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid
    );

grant usage on schema contatos to ${appUser};
grant select, insert, update on contatos.contato to ${appUser};

-- Quem fez: time Performa (OPERADOR) ou o próprio cliente. Alimenta a aba Histórico da ficha.
alter table auditoria.evento_auditoria add column ator_tipo varchar(10);
create index ix_evento_auditoria_tenant on auditoria.evento_auditoria (tenant_id, em desc);
