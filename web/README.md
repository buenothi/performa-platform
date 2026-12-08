# web

Workspace Angular com as duas faces da plataforma e a biblioteca comum:

| Projeto | Para quem | Porta local | BFF |
|---|---|---|---|
| `service-manager` | Time Performa | 4200 | `http://localhost:8081` |
| `smart-cloud` | Clientes | 4201 | `http://localhost:8082` |
| `shared` | Sessão, interceptor de 401, moldura e tokens da marca | — | — |

O navegador sempre fala com o **BFF**, nunca direto com o Angular nem com a API: o BFF guarda os
tokens, faz o login no Auth Server e repassa `/api/**` ao core-api. Em desenvolvimento, rode o
`ng serve` e abra o endereço do BFF (o BFF encaminha o resto das rotas para o dev server).

Para ver as telas sem subir o backend, use a API simulada (dados de exemplo, sem login):
`npm run dev:service-manager` ou `npm run dev:smart-cloud`. Detalhes em [mock/README.md](mock/README.md).

```bash
npm ci
npm run start:service-manager   # depois abra http://localhost:8081
npm run start:smart-cloud       # depois abra http://localhost:8082
npm test                        # testes da biblioteca shared
npm run build                   # build de produção das duas apps
```
