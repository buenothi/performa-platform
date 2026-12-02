create schema if not exists auditoria;

-- Somente inserção: a aplicação não recebe update nem delete.
create table auditoria.evento_auditoria (
    id         uuid         primary key,
    tenant_id  uuid,
    ator_id    varchar(64),
    acao       varchar(60)  not null,
    recurso    varchar(60)  not null,
    recurso_id uuid,
    antes      jsonb,
    depois     jsonb,
    ip         inet,
    em         timestamptz  not null
);

create index ix_evento_auditoria_recurso on auditoria.evento_auditoria (recurso, recurso_id, em desc);

grant usage on schema auditoria to ${appUser};
grant select, insert on auditoria.evento_auditoria to ${appUser};
