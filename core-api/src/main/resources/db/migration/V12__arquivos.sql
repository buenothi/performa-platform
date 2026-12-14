-- Módulo Arquivos: um índice de todos os arquivos (contratos e, depois, outros anexos) que diz em que destino cada um
-- está (banco, S3/MinIO, Google Drive ou Dropbox). Trocar o destino não perde os antigos: cada arquivo é lido de onde
-- o índice aponta, e a migração em Configurações > Armazenamento move os que ficaram para trás.
create schema if not exists arquivos;
grant usage on schema arquivos to ${appUser};

create table arquivos.arquivo (
    chave           varchar(300)  primary key,
    tenant_id       uuid          not null,
    tipo_conteudo   varchar(100)  not null,
    tamanho         bigint        not null,
    sha256          char(64)      not null,
    -- Caminho para pessoas (pastas no Drive/Dropbox), ex.: Contratos/Empresa X/CT-2026-0001.pdf
    caminho_legivel varchar(500),
    destino         varchar(20)   not null,
    -- Onde o destino guardou: chave no S3, id do arquivo no Drive ou no Dropbox. No banco, a própria chave.
    referencia      varchar(600)  not null,
    criado_em       timestamptz   not null default now(),
    movido_em       timestamptz
);
create index arquivo_destino on arquivos.arquivo (destino);

-- Conteúdo dos arquivos que estão no destino BANCO (o padrão até alguém escolher outro).
create table arquivos.conteudo (
    chave     varchar(300) primary key,
    tenant_id uuid         not null,
    conteudo  bytea        not null
);

-- Destino dos arquivos novos. Uma linha só; sem ela, vale BANCO.
create table arquivos.configuracao (
    id             smallint    primary key default 1 check (id = 1),
    destino        varchar(20) not null,
    versao         bigint      not null default 0,
    atualizado_em  timestamptz not null,
    atualizado_por varchar(64) not null
);

-- Os PDFs que estavam em contratos.arquivo passam para o módulo novo, no destino BANCO.
insert into arquivos.conteudo (chave, tenant_id, conteudo)
select chave, tenant_id, conteudo from contratos.arquivo;

insert into arquivos.arquivo (chave, tenant_id, tipo_conteudo, tamanho, sha256, caminho_legivel, destino, referencia, criado_em)
select a.chave, a.tenant_id, a.tipo_conteudo, octet_length(a.conteudo), encode(sha256(a.conteudo), 'hex'),
       'Contratos/' || coalesce(nullif(regexp_replace(e.razao_social, '[\\/:*?"<>|]', '-', 'g'), ''), a.tenant_id::text)
           || '/' || c.numero || ' - ' || left(d.id::text, 8) || '.pdf',
       'BANCO', a.chave, a.criado_em
from contratos.arquivo a
left join contratos.documento d on d.chave_arquivo = a.chave
left join contratos.contrato c on c.id = d.contrato_id
left join clientes.empresa e on e.id = a.tenant_id;

drop table contratos.arquivo;

-- Isolamento por tenant (ADR-005), igual ao de contratos.arquivo: o time vê tudo; o cliente, só o da empresa dele.
do $$
declare
    tabela text;
begin
    foreach tabela in array array['arquivo', 'conteudo']
    loop
        execute format('alter table arquivos.%I enable row level security', tabela);
        execute format('alter table arquivos.%I force row level security', tabela);
        execute format($p$
            create policy %I on arquivos.%I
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

-- Todos leem o destino (um anexo do cliente também precisa saber para onde vai); só o time muda.
alter table arquivos.configuracao enable row level security;
alter table arquivos.configuracao force row level security;
create policy configuracao_leitura on arquivos.configuracao for select using (true);
create policy configuracao_operador on arquivos.configuracao for all
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');

grant select, insert, update on arquivos.arquivo to ${appUser};
grant select, insert, delete on arquivos.conteudo to ${appUser};
grant select, insert, update on arquivos.configuracao to ${appUser};
