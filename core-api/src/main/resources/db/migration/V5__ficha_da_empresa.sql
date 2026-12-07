-- Ficha completa da empresa: inscrições, porte, origem e endereços.
alter table clientes.empresa
    add column inscricao_estadual  varchar(20),
    add column inscricao_municipal varchar(20),
    add column porte               varchar(10) check (porte in ('MEI', 'ME', 'EPP', 'MEDIO', 'GRANDE')),
    add column origem              varchar(20) check (origem in ('INDICACAO', 'CONTADOR_PARCEIRO', 'SITE', 'REDES_SOCIAIS', 'PROSPECCAO', 'OUTRO'));

-- Endereços fazem parte do agregado Empresa: no máximo um de cada tipo.
create table clientes.endereco (
    id          uuid         primary key,
    tenant_id   uuid         not null,
    empresa_id  uuid         not null references clientes.empresa (id),
    tipo        varchar(10)  not null check (tipo in ('SEDE', 'COBRANCA', 'ENTREGA')),
    cep         varchar(8)   not null,
    logradouro  varchar(200) not null,
    numero      varchar(20)  not null,
    complemento varchar(100),
    bairro      varchar(100),
    municipio   varchar(100) not null,
    -- Exigido pela NFS-e no módulo de faturamento.
    codigo_ibge varchar(7),
    uf          varchar(2)   not null,
    constraint uk_endereco_tipo unique (empresa_id, tipo),
    constraint ck_endereco_tenant check (tenant_id = empresa_id)
);

alter table clientes.endereco enable row level security;
alter table clientes.endereco force row level security;

create policy endereco_isolamento on clientes.endereco
    using (
        current_setting('app.tenant_type', true) = 'OPERADOR'
        or tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid
    )
    with check (
        current_setting('app.tenant_type', true) = 'OPERADOR'
        or tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid
    );

grant select, insert, update, delete on clientes.endereco to ${appUser};
