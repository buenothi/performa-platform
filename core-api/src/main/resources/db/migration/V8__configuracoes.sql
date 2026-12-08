create schema if not exists configuracoes;
grant usage on schema configuracoes to ${appUser};

-- Dados da Performa (contratada nos contratos). Uma linha só; até existir, valem as variáveis performa.contratada.*.
create table configuracoes.dados_performa (
    id             smallint     primary key default 1 check (id = 1),
    razao_social   varchar(200) not null,
    nome_fantasia  varchar(200),
    cnpj           varchar(14),
    endereco       varchar(400),
    email          varchar(320),
    telefone       varchar(11),
    site           varchar(200),
    versao         bigint       not null default 0,
    atualizado_em  timestamptz  not null,
    atualizado_por varchar(64)  not null
);

grant select, insert, update on configuracoes.dados_performa to ${appUser};

-- Todos leem (o PDF do contrato usa estes dados também quando o cliente aceita); só o time Performa grava.
alter table configuracoes.dados_performa enable row level security;
alter table configuracoes.dados_performa force row level security;
create policy dados_performa_leitura on configuracoes.dados_performa for select using (true);
create policy dados_performa_insercao on configuracoes.dados_performa for insert
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');
create policy dados_performa_alteracao on configuracoes.dados_performa for update
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');
