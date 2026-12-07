#!/usr/bin/env bash
# Cria um usuário de cliente para testar o Smart Cloud enquanto não existe a tela de convite.
# Uso (na pasta deploy, com o Compose no ar):
#   ./scripts/usuario-cliente-de-teste.sh <id-da-empresa> <email> <senha> [papel]
# O id da empresa está na URL da ficha no Service Manager (/empresas/<id>).
# Papel: CLIENTE_ADMIN (padrão, edita), CLIENTE_FINANCEIRO ou CLIENTE_LEITOR (só leem).
# Só para desenvolvimento: o convite de verdade chega com o módulo de usuários.
set -euo pipefail

if [ $# -lt 3 ]; then
  sed -n '2,7p' "$0" | sed 's/^# \{0,1\}//'
  exit 1
fi

empresa="$1"
email="$(printf '%s' "$2" | tr '[:upper:]' '[:lower:]')"
senha="$3"
papel="${4:-CLIENTE_ADMIN}"

cd "$(dirname "$0")/.."

razao="$(docker compose exec -T postgres psql -U postgres -d performa_core -tA \
  -v empresa="$empresa" <<'SQL'
select razao_social from clientes.empresa where id = :'empresa';
SQL
)"
if [ -z "$razao" ]; then
  echo "Empresa $empresa não encontrada no Core." >&2
  exit 1
fi

docker compose exec -T postgres psql -U postgres -d performa_auth -v ON_ERROR_STOP=1 \
  -v empresa="$empresa" -v razao="$razao" -v email="$email" -v senha="$senha" -v papel="$papel" <<'SQL'
create extension if not exists pgcrypto;
insert into identidade.tenant (id, slug, nome, tipo)
values (:'empresa', 'cliente-' || left(:'empresa', 8), :'razao', 'CLIENTE')
on conflict (id) do nothing;
insert into identidade.usuario (id, email, nome, senha_hash, ativo)
values (gen_random_uuid(), :'email', split_part(:'email', '@', 1), '{bcrypt}' || crypt(:'senha', gen_salt('bf', 10)), true)
on conflict (email) do update set senha_hash = excluded.senha_hash;
insert into identidade.associacao (usuario_id, tenant_id, papeis)
select id, :'empresa', array[:'papel'] from identidade.usuario where email = :'email'
on conflict (usuario_id, tenant_id) do update set papeis = excluded.papeis;
SQL

echo "Pronto: entre em http://localhost:8082 com $email ($papel de \"$razao\")."
