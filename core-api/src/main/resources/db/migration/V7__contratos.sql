create schema if not exists contratos;

-- Modelos de documento da Performa (ADR-0006). Só o time Performa (OPERADOR) enxerga.
create table contratos.modelo (
    id             uuid         primary key,
    nome           varchar(150) not null,
    descricao      varchar(500),
    -- Alterações ainda não publicadas; null quando o modelo está igual à última versão.
    rascunho       text,
    criado_em      timestamptz  not null,
    criado_por     varchar(64)  not null,
    atualizado_em  timestamptz  not null,
    atualizado_por varchar(64)  not null,
    versao         bigint       not null default 0
);

-- Versão publicada: imutável (a aplicação não recebe update nem delete).
create table contratos.modelo_versao (
    id                uuid          primary key,
    modelo_id         uuid          not null references contratos.modelo (id),
    numero            integer       not null,
    corpo             text          not null,
    referencias       varchar(120)[] not null default '{}',
    variaveis_manuais varchar(60)[]  not null default '{}',
    publicada_em      timestamptz   not null,
    publicada_por     varchar(64)   not null,
    constraint uq_modelo_versao unique (modelo_id, numero)
);

alter table contratos.modelo enable row level security;
alter table contratos.modelo force row level security;
create policy modelo_operador on contratos.modelo
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');

alter table contratos.modelo_versao enable row level security;
alter table contratos.modelo_versao force row level security;
create policy modelo_versao_operador on contratos.modelo_versao
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');

-- Numeração PC-2026-0001.
create sequence contratos.numero_contrato;

create table contratos.contrato (
    id                      uuid          primary key,
    tenant_id               uuid          not null,
    empresa_id              uuid          not null references clientes.empresa (id),
    numero                  varchar(20)   not null unique,
    status                  varchar(30)   not null,
    modelo_versao_id        uuid          not null references contratos.modelo_versao (id),
    signatario_id           uuid          references contatos.contato (id),
    vigencia_inicio         date,
    vigencia_meses          integer       not null,
    renovacao_automatica    boolean       not null,
    indice_reajuste         varchar(10)   not null,
    aviso_previo_dias       integer       not null,
    fidelidade_meses        integer,
    valor_mensal_total      numeric(14,2) not null,
    valor_implantacao_total numeric(14,2) not null,
    documento_id            uuid,
    ativado_em              timestamptz,
    criado_em               timestamptz   not null,
    criado_por              varchar(64)   not null,
    atualizado_em           timestamptz   not null,
    atualizado_por          varchar(64)   not null,
    versao                  bigint        not null default 0,
    constraint ck_contrato_tenant check (tenant_id = empresa_id),
    constraint ck_contrato_status check (status in ('RASCUNHO', 'AGUARDANDO_ASSINATURA', 'ASSINADO', 'ATIVO', 'CANCELADO'))
);

create index ix_contrato_empresa on contratos.contrato (empresa_id, criado_em desc);
create index ix_contrato_status on contratos.contrato (status, vigencia_inicio);

create table contratos.item_contrato (
    contrato_id       uuid          not null references contratos.contrato (id),
    ordem             integer       not null,
    tenant_id         uuid          not null,
    descricao         varchar(300)  not null,
    quantidade        integer       not null check (quantidade > 0),
    valor_unitario    numeric(14,2) not null check (valor_unitario >= 0),
    valor_implantacao numeric(14,2) not null check (valor_implantacao >= 0),
    primary key (contrato_id, ordem)
);

-- Valores das variáveis {{manual.*}} do modelo.
create table contratos.contrato_variavel (
    contrato_id uuid        not null references contratos.contrato (id),
    nome        varchar(60) not null,
    tenant_id   uuid        not null,
    valor       text        not null,
    primary key (contrato_id, nome)
);

-- Linha do tempo. Somente inserção.
create table contratos.historico_status (
    contrato_id uuid         not null references contratos.contrato (id),
    ordem       integer      not null,
    tenant_id   uuid         not null,
    de          varchar(30),
    para        varchar(30)  not null,
    motivo      varchar(1000),
    ator_id     varchar(64)  not null,
    ator_tipo   varchar(10)  not null,
    em          timestamptz  not null,
    primary key (contrato_id, ordem)
);

-- Documento gerado para assinatura: prova de qual texto (versão do modelo) e quais dados geraram o PDF.
-- Nesta fase guarda também o aceite simples; a tabela de assinaturas chega com a Clicksign.
create table contratos.documento (
    id                  uuid          primary key,
    tenant_id           uuid          not null,
    contrato_id         uuid          not null references contratos.contrato (id),
    modelo_versao_id    uuid          not null references contratos.modelo_versao (id),
    variaveis           text          not null,
    hash_sha256         char(64)      not null,
    chave_arquivo       varchar(300)  not null,
    tamanho             bigint        not null,
    gerado_em           timestamptz   not null,
    gerado_por          varchar(64)   not null,
    provedor_assinatura varchar(30)   not null,
    aceito_por          varchar(64),
    aceito_em           timestamptz,
    aceite_ip           varchar(64),
    aceite_user_agent   varchar(400),
    hash_confirmado     char(64)
);

alter table contratos.contrato
    add constraint fk_contrato_documento foreign key (documento_id) references contratos.documento (id);

-- PDFs. Começa no banco; o adaptador troca por MinIO/S3 sem mudar o resto.
create table contratos.arquivo (
    chave          varchar(300) primary key,
    tenant_id      uuid         not null,
    tipo_conteudo  varchar(100) not null,
    conteudo       bytea        not null,
    criado_em      timestamptz  not null default now()
);

-- Isolamento por tenant (ADR-005): o time Performa vê tudo; o cliente, só o que é da própria empresa.
do $$
declare
    tabela text;
begin
    foreach tabela in array array['contrato', 'item_contrato', 'contrato_variavel', 'historico_status', 'documento', 'arquivo']
    loop
        execute format('alter table contratos.%I enable row level security', tabela);
        execute format('alter table contratos.%I force row level security', tabela);
        execute format($p$
            create policy %I on contratos.%I
                using (
                    current_setting('app.tenant_type', true) = 'OPERADOR'
                    or tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid
                )
                with check (
                    current_setting('app.tenant_type', true) = 'OPERADOR'
                    or tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid
                )
            $p$, tabela || '_isolamento', tabela);
    end loop;
end
$$;

grant usage on schema contratos to ${appUser};
grant select, insert, update on contratos.modelo to ${appUser};
grant select, insert on contratos.modelo_versao to ${appUser};
grant usage, select on sequence contratos.numero_contrato to ${appUser};
grant select, insert, update on contratos.contrato to ${appUser};
grant select, insert, update, delete on contratos.item_contrato to ${appUser};
grant select, insert, update, delete on contratos.contrato_variavel to ${appUser};
grant select, insert on contratos.historico_status to ${appUser};
grant select, insert, update on contratos.documento to ${appUser};
grant select, insert on contratos.arquivo to ${appUser};
