create schema if not exists notificacoes;
grant usage on schema notificacoes to ${appUser};

-- Configurações > Alertas: cada tipo de alerta ligado ou não, o limite de dias e os destinos.
create table notificacoes.regra (
    tipo           varchar(40) primary key,
    ativa          boolean     not null default false,
    dias           integer,
    versao         bigint      not null default 0,
    atualizado_em  timestamptz not null,
    atualizado_por varchar(64) not null
);

create table notificacoes.regra_destino (
    tipo   varchar(40) not null references notificacoes.regra (tipo) on delete cascade,
    ordem  integer     not null,
    canal  varchar(20) not null check (canal in ('SLACK', 'TEAMS', 'WHATSAPP_OFICIAL', 'EVOLUTION')),
    para   varchar(80) not null default '',
    primary key (tipo, ordem)
);

-- Fila e histórico dos envios. A chave + destino impede mandar o mesmo alerta duas vezes.
create table notificacoes.envio (
    id                uuid          primary key,
    chave             varchar(200)  not null,
    canal             varchar(20)   not null,
    para              varchar(80)   not null default '',
    origem            varchar(40)   not null,
    titulo            varchar(200)  not null,
    texto             varchar(2000) not null,
    link              varchar(500),
    status            varchar(10)   not null check (status in ('PENDENTE', 'ENVIADO', 'FALHOU')),
    tentativas        integer       not null default 0,
    proxima_tentativa timestamptz,
    ultimo_erro       varchar(1000),
    criado_em         timestamptz   not null,
    enviado_em        timestamptz,
    constraint uq_envio_chave_destino unique (chave, canal, para)
);
create index ix_envio_pendente on notificacoes.envio (proxima_tentativa) where status = 'PENDENTE';
create index ix_envio_criado on notificacoes.envio (criado_em desc);

-- Lembretes agendados pelo time.
create table notificacoes.lembrete (
    id              uuid          primary key,
    empresa_id      uuid,
    texto           varchar(1000) not null,
    quando          timestamptz   not null,
    canal           varchar(20)   not null,
    para            varchar(80)   not null default '',
    status          varchar(10)   not null check (status in ('AGENDADO', 'DISPARADO', 'CANCELADO')),
    criado_por      varchar(64)   not null,
    criado_por_nome varchar(150),
    criado_em       timestamptz   not null,
    disparado_em    timestamptz
);
create index ix_lembrete_agendado on notificacoes.lembrete (quando) where status = 'AGENDADO';
create index ix_lembrete_empresa on notificacoes.lembrete (empresa_id, quando);

grant select, insert, update on notificacoes.regra to ${appUser};
grant select, insert, update, delete on notificacoes.regra_destino to ${appUser};
grant select, insert, update, delete on notificacoes.envio to ${appUser};
grant select, insert, update on notificacoes.lembrete to ${appUser};

-- Só o time Performa. Os jobs e os ouvintes de eventos rodam como OPERADOR ("sistema").
do $$
declare
    tabela text;
begin
    foreach tabela in array array['regra', 'regra_destino', 'envio', 'lembrete']
    loop
        execute format('alter table notificacoes.%I enable row level security', tabela);
        execute format('alter table notificacoes.%I force row level security', tabela);
        execute format($p$create policy %I on notificacoes.%I
                           using (current_setting('app.tenant_type', true) = 'OPERADOR')
                           with check (current_setting('app.tenant_type', true) = 'OPERADOR')$p$,
                       tabela || '_operador', tabela);
    end loop;
end
$$;
