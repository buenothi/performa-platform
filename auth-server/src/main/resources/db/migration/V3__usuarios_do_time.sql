-- Gestão de usuários do time pelo Service Manager (Configurações > Usuários).

alter table identidade.usuario add column ultimo_acesso_em timestamptz;

-- Link de convite (ou de nova senha): o usuário define a senha por ele. Guardamos só o hash do token.
create table identidade.convite (
    id          uuid        primary key,
    usuario_id  uuid        not null references identidade.usuario (id),
    token_hash  varchar(64) not null unique,
    criado_em   timestamptz not null default now(),
    criado_por  uuid        references identidade.usuario (id),
    expira_em   timestamptz not null,
    usado_em    timestamptz,
    revogado_em timestamptz
);

create index ix_convite_usuario on identidade.convite (usuario_id, criado_em desc);
