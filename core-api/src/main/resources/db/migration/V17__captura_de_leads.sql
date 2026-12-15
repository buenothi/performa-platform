-- Captura de leads pela página pública (Smart Cloud /conhecer) e, na fase 2, pelos webhooks da Meta e do LinkedIn.

-- De onde o lead veio, como chegou na URL (parâmetros UTM dos links da bio e dos anúncios). O canal do lead é
-- deduzido do utm_source; aqui fica o valor original, para comparar campanhas e criativos.
alter table vendas.lead add column utm_source   varchar(100);
alter table vendas.lead add column utm_medium   varchar(100);
alter table vendas.lead add column utm_campaign varchar(150);
alter table vendas.lead add column utm_content  varchar(150);

-- Quem preenche de novo (mesmo WhatsApp ou e-mail) com o lead ainda em aberto não vira um lead repetido.
create index ix_lead_whatsapp on vendas.lead (whatsapp) where whatsapp is not null;
create index ix_lead_email on vendas.lead (email) where email is not null;

-- Rodízio: quem do time recebe os leads capturados, um de cada vez. A vez é de quem recebeu há mais tempo
-- (ou nunca recebeu); empate vai pela ordem da lista.
create table vendas.rodizio (
    pessoa_id      varchar(64)  primary key,
    pessoa_nome    varchar(200),
    ordem          integer      not null,
    ultimo_lead_em timestamptz
);

alter table vendas.rodizio enable row level security;
alter table vendas.rodizio force row level security;
create policy rodizio_operador on vendas.rodizio
    using (current_setting('app.tenant_type', true) = 'OPERADOR')
    with check (current_setting('app.tenant_type', true) = 'OPERADOR');

grant select, insert, update, delete on vendas.rodizio to ${appUser};
