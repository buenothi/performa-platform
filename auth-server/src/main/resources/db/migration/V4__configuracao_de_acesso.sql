-- Regras de acesso do time, editáveis em Configurações > Acesso. Uma linha só; sem ela valem os padrões.
create table identidade.configuracao_acesso (
    id                     smallint    primary key default 1 check (id = 1),
    validade_convite_horas integer     not null check (validade_convite_horas between 1 and 720),
    -- Vazio: qualquer domínio. Com itens: e-mail de usuário novo do time precisa ser de um deles; o login
    -- federado (ADR-011) usa a mesma lista quando entrar.
    dominios_liberados     text[]      not null default '{}',
    atualizado_em          timestamptz not null default now(),
    atualizado_por         uuid        references identidade.usuario (id)
);
