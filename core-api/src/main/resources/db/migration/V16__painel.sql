-- Fase 1 do painel principal (V16: vem depois de V12-V15 dos PRs 24 a 27): responsável Performa por empresa e a projeção das mudanças de estágio.

-- Pessoa do time que cuida da empresa (sub do token, usuário do Auth Server). Opcional: empresa sem responsável
-- aparece no painel como "sem responsável".
alter table clientes.empresa add column responsavel_id varchar(64);
create index ix_empresa_responsavel on clientes.empresa (responsavel_id);

-- Uma linha por entrada da empresa num estágio, alimentada pelos eventos EmpresaCriada e EstagioDaEmpresaAlterado
-- (listener do módulo Painel). Serve ao tempo médio em cada estágio e ao tempo do lead ao cliente ativo.
-- Sem RLS, como a auditoria: o listener roda depois do commit, sem tenant, e só o time lê (painel exige clientes:ler).
create schema if not exists painel;
grant usage on schema painel to ${appUser};

create table painel.mudanca_de_estagio (
    id         uuid        primary key,   -- id do evento: reentrega do outbox não duplica
    empresa_id uuid        not null,
    de         varchar(20),
    para       varchar(20) not null,
    em         timestamptz not null
);

create index ix_mudanca_de_estagio_empresa on painel.mudanca_de_estagio (empresa_id, em);
create index ix_mudanca_de_estagio_em on painel.mudanca_de_estagio (em);

grant select, insert on painel.mudanca_de_estagio to ${appUser};

-- Histórico que já existe: a trilha de auditoria guarda a criação e cada mudança de estágio.
insert into painel.mudanca_de_estagio (id, empresa_id, de, para, em)
select id, recurso_id, null, 'LEAD', em
  from auditoria.evento_auditoria
 where acao = 'EMPRESA_CRIADA' and recurso = 'empresa' and recurso_id is not null
on conflict (id) do nothing;

insert into painel.mudanca_de_estagio (id, empresa_id, de, para, em)
select id, recurso_id, depois ->> 'de', depois ->> 'para', em
  from auditoria.evento_auditoria
 where acao = 'ESTAGIO_ALTERADO' and recurso = 'empresa' and recurso_id is not null and depois ->> 'para' is not null
on conflict (id) do nothing;

-- Empresa sem o registro de criação na auditoria: usa a data de cadastro como entrada em Lead. A tabela de empresas
-- tem RLS forçado (vale também para o dono); nesta transação a migração lê como o time Performa.
select set_config('app.tenant_type', 'OPERADOR', true);
insert into painel.mudanca_de_estagio (id, empresa_id, de, para, em)
select gen_random_uuid(), e.id, null, 'LEAD', e.criado_em
  from clientes.empresa e
 where not exists (select 1 from painel.mudanca_de_estagio m where m.empresa_id = e.id and m.de is null);
