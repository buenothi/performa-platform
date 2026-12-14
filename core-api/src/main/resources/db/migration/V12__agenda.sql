-- Agenda: cada pessoa do time conecta a própria agenda do Google ou do Outlook (OAuth). Os tokens chegam cifrados
-- pela aplicação (AES-GCM, chave PERFORMA_CHAVE_SEGREDOS, contexto amarrado ao id da conexão).
create schema if not exists agenda;
grant usage on schema agenda to ${appUser};

create table agenda.conexao (
    id                     uuid         primary key,
    usuario_id             varchar(64)  not null,
    provedor               varchar(20)  not null,
    conta                  varchar(320),
    refresh_token          text         not null,
    access_token           text,
    access_token_expira_em timestamptz,
    escopos                varchar(1000),
    situacao               varchar(20)  not null check (situacao in ('ATIVA', 'RECONECTAR')),
    conectada_em           timestamptz  not null,
    atualizada_em          timestamptz  not null,
    unique (usuario_id, provedor)
);

-- "Conectar" em andamento: o state (só o hash) e o verificador PKCE, por 10 minutos e uso único.
create table agenda.autorizacao_pendente (
    hash_do_state varchar(64) primary key,
    usuario_id    varchar(64) not null,
    provedor      varchar(20) not null,
    verificador   varchar(128) not null,
    expira_em     timestamptz not null
);

grant select, insert, update, delete on agenda.conexao to ${appUser};
grant select, insert, delete on agenda.autorizacao_pendente to ${appUser};

-- Só o time Performa. Cada pessoa só lê as próprias conexões: a aplicação filtra por usuario_id (o sub do token).
alter table agenda.conexao enable row level security;
alter table agenda.conexao force row level security;
create policy conexao_operador on agenda.conexao
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');

alter table agenda.autorizacao_pendente enable row level security;
alter table agenda.autorizacao_pendente force row level security;
create policy autorizacao_pendente_operador on agenda.autorizacao_pendente
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');
