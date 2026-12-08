# API simulada

Para ver e testar o layout das duas faces sem subir Postgres, Auth Server, Core API e BFF.
Não tem login: cada face já entra com um usuário pronto.

```bash
cd web
npm ci
npm run dev:service-manager   # http://localhost:4200, usuário do time (PERFORMA_ADMIN)
npm run dev:smart-cloud       # http://localhost:4201, administrador do cliente (CLIENTE_ADMIN)
```

Dá para rodar as duas ao mesmo tempo, em dois terminais. A API simulada sobe junto com a primeira e é
compartilhada: um contato criado no Service Manager aparece no Smart Cloud. Ctrl+C encerra.

## O que tem

- 10 empresas, uma em cada estágio do ciclo (Lead a Encerrado), de segmentos diferentes, com e sem
  endereço de cobrança, uma pessoa física.
- Contatos com papéis variados. A empresa do cliente (Silva & Moraes) fica com o cadastro pela metade, para
  ver as pendências: sem quantidade de usuários, CEP sem código IBGE e sem signatário.
- Contratos: um modelo publicado ("Prestação de serviços gerenciados"), um rascunho pronto para enviar
  (Sorriso Pleno) e um contrato aguardando aceite na empresa do cliente, para ver o aceite no Smart Cloud.
  A prévia imita o motor de modelos (troca variáveis e repete `{{#each itens}}`) e o link do PDF abre o
  contrato em HTML. Código em `contratos-simulados.mjs`.
- Histórico, consulta de CNPJ e de CEP (qualquer número válido devolve um cadastro de exemplo).
- Tudo que você cadastra, edita ou remove vale até parar o processo; ao subir de novo, os dados voltam ao
  original.

`MOCK_ATRASO_MS` muda o atraso das respostas (padrão 250 ms, para ver os esqueletos de carregamento):
`MOCK_ATRASO_MS=2000 npm run dev:smart-cloud`.

## Como funciona

`api-simulada.mjs` é um servidor Node sem dependências que imita as rotas de `docs/api/openapi.yaml`:
porta 3901 responde como usuário do time e 3902 como usuário do cliente. `proxy.*.json` faz o `ng serve`
mandar `/api` e `/logout` para a porta certa. Rota nova no contrato precisa entrar aqui também para aparecer
na simulação; o que não estiver simulado responde 404 com o nome da rota.

Isto é só para desenvolvimento de tela: não vai para o build nem para as imagens Docker.

## macOS antigo

O `dev:*` usa o Sass em JavaScript (`NG_BUILD_SASS_EMBEDDED=0`), porque o binário do `sass-embedded` só roda
a partir do macOS 14. Para `npm run build` ou `start:*` num macOS mais antigo, use a mesma variável:
`NG_BUILD_SASS_EMBEDDED=0 npm run build`.
