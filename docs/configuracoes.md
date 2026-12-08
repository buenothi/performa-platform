# Configurações (Service Manager)

Item **Configurações** (engrenagem) no fim do menu do Service Manager. Aparece só para quem tem
`configuracoes:ler`, hoje o papel `PERFORMA_ADMIN`. Cada ajuste é uma aba com rota própria
(`/configuracoes/<aba>`); para um ajuste novo, acrescente a aba em `ModuloConfiguracoes` e a rota em
`app.routes.ts`.

## Usuários

Pessoas do time Performa que entram no Service Manager. Os usuários moram no **Auth Server** (ADR-0004);
o BFF encaminha `/api/v1/usuarios/**` para lá com o token do administrador
([contrato](api/usuarios-auth-server.yaml)). Clientes entram pelo Smart Cloud e não aparecem aqui.

- **Novo usuário:** nome, e-mail e papéis. O sistema gera um **link de convite** (72 h, uso único) que o
  administrador copia e manda à pessoa (WhatsApp, e-mail). Pelo link a pessoa cria a própria senha
  (mínimo 12 caracteres) em `auth.../convite/<token>`. A senha nunca passa pelo administrador e o banco
  guarda só o hash do token.
- **Gerar link para nova senha:** mesmo mecanismo, para quem esqueceu a senha ou perdeu o convite. Invalida
  os links anteriores.
- **Editar nome e papéis:** as sessões abertas da pessoa caem e os papéis novos valem no próximo login.
- **Desativar / reativar:** desativar derruba as sessões na hora e invalida links pendentes.
- Travas: ninguém desativa a si mesmo nem tira o próprio papel de administrador, e o time sempre mantém
  pelo menos um administrador ativo. O e-mail não muda depois do cadastro.

Papéis: Administrador, Comercial, Financeiro, Jurídico e Técnico. O que cada um pode fazer está em
`core-api/.../shared/Permissoes.java`.

**Ainda não tem:** envio automático do convite por e-mail (precisa de um provedor de e-mail) e a
verificação em duas etapas (TOTP), que o ADR-011 exige para o time. As duas entram com a etapa de login
Microsoft/Google e MFA.

## Dados da Performa

A Performa como contratada nos contratos: razão social, nome fantasia, CNPJ, endereço em uma linha,
e-mail, telefone e site. Módulo `configuracoes` da Core API, com a API pública `ConfiguracoesDaPerforma`
que o módulo Contratos usa ao montar `{{performa.razao_social}}`, `{{performa.documento}}` e
`{{performa.endereco}}`. Até alguém salvar, valem as variáveis `PERFORMA_*` do `deploy/.env`. Contratos já
gerados não mudam (o PDF guardado é o que foi gerado).
