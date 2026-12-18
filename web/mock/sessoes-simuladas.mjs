// Login simulado: faz o papel do BFF + Auth Server na API simulada.
// Sem sessão, /api/v1/me responde 401 e o SPA vai para /oauth2/authorization/performa, como no sistema real; aqui
// essa rota mostra uma tela para escolher com quem entrar. O cookie de sessão é por face, porque o navegador
// não separa cookies de localhost por porta.
import { readFileSync } from 'node:fs';
import { randomUUID } from 'node:crypto';
import { comSenha, convites, usuarios as usuariosDoTime } from './configuracoes-simuladas.mjs';

const agora = () => new Date().toISOString();
const ESTATICOS = new URL('../../auth-server/src/main/resources/static/', import.meta.url);

/** Cópia de core-api/.../shared/Permissoes.java: papel → permissões. Se mudar lá, mude aqui. */
const PERMISSOES = {
  PERFORMA_ADMIN: ['clientes:ler', 'clientes:criar', 'clientes:editar', 'contatos:ler', 'contatos:editar', 'auditoria:ler',
    'contratos:ler', 'contratos:editar', 'contratos:ativar', 'modelos:ler', 'modelos:editar',
    'configuracoes:ler', 'configuracoes:editar', 'usuarios:gerenciar', 'catalogo:ler', 'catalogo:editar', 'lembretes:usar', 'agenda:usar', 'telefonia:usar',
    'vendas:ler', 'vendas:editar', 'painel:financeiro', 'financeiro:ler', 'financeiro:editar', 'financeiro:configurar'],
  PERFORMA_COMERCIAL: ['clientes:ler', 'clientes:criar', 'clientes:editar', 'contatos:ler', 'contatos:editar',
    'contratos:ler', 'contratos:editar', 'modelos:ler', 'catalogo:ler', 'lembretes:usar', 'agenda:usar', 'telefonia:usar', 'vendas:ler', 'vendas:editar'],
  PERFORMA_FINANCEIRO: ['clientes:ler', 'contatos:ler', 'contratos:ler', 'catalogo:ler', 'lembretes:usar', 'agenda:usar', 'telefonia:usar',
    'financeiro:ler', 'financeiro:editar', 'financeiro:configurar'],
  PERFORMA_JURIDICO: ['clientes:ler', 'contatos:ler', 'contratos:ler', 'modelos:ler', 'modelos:editar', 'lembretes:usar', 'agenda:usar', 'telefonia:usar'],
  PERFORMA_TECNICO: ['clientes:ler', 'contatos:ler', 'contratos:ler', 'catalogo:ler', 'lembretes:usar', 'agenda:usar', 'telefonia:usar'],
  CLIENTE_ADMIN: ['minha-empresa:ler', 'minha-empresa:editar', 'contratos:aceitar', 'minha-empresa:financeiro'],
  CLIENTE_FINANCEIRO: ['minha-empresa:ler', 'minha-empresa:financeiro'],
  CLIENTE_LEITOR: ['minha-empresa:ler'],
};
const ROTULO = {
  PERFORMA_ADMIN: 'Administrador', PERFORMA_COMERCIAL: 'Comercial', PERFORMA_FINANCEIRO: 'Financeiro',
  PERFORMA_JURIDICO: 'Jurídico', PERFORMA_TECNICO: 'Técnico',
  CLIENTE_ADMIN: 'Administrador da empresa', CLIENTE_FINANCEIRO: 'Financeiro (só consulta)', CLIENTE_LEITOR: 'Consulta',
};

/**
 * Usuários de cliente (no sistema real: identidade.associacao com tenant = id da empresa). Um de cada papel na
 * Silva & Moraes (e1, a empresa com contrato aguardando aceite) e uma administradora de outra empresa, para ver
 * que cada cliente só enxerga a própria.
 */
export const usuariosDoCliente = [
  { id: 'u-cliente', nome: 'Carla Moraes', email: 'carla@exemplo.com.br', empresaId: 'e1', papeis: ['CLIENTE_ADMIN'] },
  { id: 'u-cliente-fin', nome: 'Roberto Lima', email: 'roberto@exemplo.com.br', empresaId: 'e1', papeis: ['CLIENTE_FINANCEIRO'] },
  { id: 'u-cliente-leitor', nome: 'Ana Paula Ribeiro de Albuquerque Nogueira', email: 'ana@exemplo.com.br', empresaId: 'e1', papeis: ['CLIENTE_LEITOR'] },
  // Beta Contábil tem contrato ativo: serve para ver as faturas e notas no Smart Cloud.
  { id: 'u-cliente-e4', nome: 'Marcos Teixeira', email: 'marcos@exemplo.com.br', empresaId: 'e4', papeis: ['CLIENTE_FINANCEIRO'] },
  { id: 'u-cliente-e2', nome: 'Dra. Juliana Costa', email: 'juliana@exemplo.com.br', empresaId: 'e2', papeis: ['CLIENTE_ADMIN'] },
];

const permissoesDe = (papeis) => [...new Set(papeis.flatMap((p) => PERMISSOES[p] ?? []))].sort();
const COOKIE = { time: 'pf_mock_time', cliente: 'pf_mock_cliente' };
const sessoes = new Map(); // token → usuarioId

function cookie(req, nome) {
  for (const parte of (req.headers.cookie ?? '').split(';')) {
    const [k, ...v] = parte.trim().split('=');
    if (k === nome) return v.join('=');
  }
  return null;
}

/** Monta o /me a partir do cadastro atual: papel trocado ou usuário desativado vale na hora, como no BFF. */
export function atorDaRequisicao(req, face) {
  const id = sessoes.get(cookie(req, COOKIE[face]));
  if (!id) return null;
  if (face === 'time') {
    const u = usuariosDoTime.find((x) => x.id === id);
    if (!u || u.situacao !== 'ATIVO') return null;
    return { usuarioId: u.id, nome: u.nome, email: u.email, tenantId: 't-performa', tenantType: 'OPERADOR',
      papeis: u.papeis, permissoes: permissoesDe(u.papeis) };
  }
  const u = usuariosDoCliente.find((x) => x.id === id);
  if (!u) return null;
  return { usuarioId: u.id, nome: u.nome, email: u.email, tenantId: u.empresaId, tenantType: 'CLIENTE',
    papeis: u.papeis, permissoes: permissoesDe(u.papeis) };
}

const esc = (t) => String(t ?? '').replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

function pagina(res, titulo, corpo, status = 200) {
  res.writeHead(status, { 'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store' });
  res.end(`<!doctype html><html lang="pt-BR"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1"><title>${esc(titulo)} | Performa (simulado)</title>
<link rel="stylesheet" href="/mock/login.css"><style>
.card { max-width: 480px; }
.simulado { margin: -12px 0 20px; padding: 10px 12px; border-radius: 10px; background: #fff4e5; color: #6b3b00; font-size: .875rem; }
.grupo { margin: 20px 0 8px; font-size: .8125rem; font-weight: 700; text-transform: uppercase; letter-spacing: .04em; color: var(--ink-2); }
.pessoas { list-style: none; margin: 0; padding: 0; display: grid; gap: 8px; }
.pessoa { all: unset; box-sizing: border-box; display: grid; grid-template-columns: 1fr auto; gap: 2px 12px; width: 100%;
  padding: 12px 14px; border: 1px solid var(--line); border-radius: 12px; cursor: pointer; }
.pessoa:hover { border-color: var(--brand); background: #fff8f5; }
.pessoa:focus-visible { outline: 3px solid var(--brand-dark); outline-offset: 2px; }
.pessoa[disabled] { cursor: not-allowed; opacity: .6; background: var(--bg-alt); }
.pessoa strong { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pessoa .papel { grid-row: span 2; align-self: center; font-size: .8125rem; color: var(--ink-2); text-align: right; }
.pessoa .email { font-size: .875rem; color: var(--ink-2); }
</style></head><body><main class="card" aria-labelledby="titulo">
<img class="marca" src="/mock/logo-performa.png" alt="Performa Cloud Services" width="402" height="134">
${corpo}</main></body></html>`);
}

function botao(u, papel, bloqueio) {
  return `<li><button class="pessoa" name="usuarioId" value="${esc(u.id)}"${bloqueio ? ` disabled title="${esc(bloqueio)}"` : ''}>
<strong>${esc(u.nome)}</strong><span class="papel">${esc(bloqueio ?? papel)}</span><span class="email">${esc(u.email)}</span></button></li>`;
}

function telaDeLogin(res, face, empresas, aviso = '') {
  const rotulos = (papeis) => papeis.map((p) => ROTULO[p] ?? p).join(', ');
  let lista;
  if (face === 'time') {
    const bloqueio = (u) => (u.situacao === 'DESATIVADO' ? 'Desativado' : u.situacao === 'CONVITE_PENDENTE' ? 'Convite pendente' : null);
    lista = `<ul class="pessoas">${[...usuariosDoTime].sort((a, b) => a.nome.localeCompare(b.nome))
      .map((u) => botao(u, rotulos(u.papeis), bloqueio(u))).join('')}</ul>`;
  } else {
    const ids = [...new Set(usuariosDoCliente.map((u) => u.empresaId))];
    lista = ids.map((id) => {
      const e = empresas.find((x) => x.id === id);
      return `<p class="grupo">${esc(e?.nomeFantasia ?? e?.razaoSocial ?? id)}</p><ul class="pessoas">${usuariosDoCliente
        .filter((u) => u.empresaId === id).map((u) => botao(u, rotulos(u.papeis))).join('')}</ul>`;
    }).join('');
  }
  pagina(res, 'Entrar', `<h1 id="titulo">Entrar como</h1>
<p class="simulado">Login simulado, só para desenvolvimento. No sistema real, aqui fica o Auth Server, com e-mail, senha e MFA.</p>
${aviso}<form method="post" action="/mock/entrar">${lista}</form>
<p class="rodape">${face === 'time'
    ? 'Quem você convidar em Configurações > Usuários aparece aqui depois de abrir o link do convite.'
    : 'Cada pessoa vê só a própria empresa. Financeiro e Consulta só leem; aceitar contrato é do administrador.'}</p>`);
}

async function lerFormulario(req) {
  let texto = '';
  for await (const parte of req) texto += parte;
  return new URLSearchParams(texto);
}

function redirecionar(res, para, extra = {}) {
  res.writeHead(303, { location: para, 'cache-control': 'no-store', ...extra });
  res.end();
}

function estatico(res, arquivo, tipo) {
  try {
    res.writeHead(200, { 'content-type': tipo, 'cache-control': 'max-age=3600' });
    res.end(readFileSync(new URL(arquivo, ESTATICOS)));
  } catch {
    res.writeHead(404);
    res.end();
  }
}

function telaDoConvite(res, token) {
  const c = convites.get(token);
  const u = c && usuariosDoTime.find((x) => x.id === c.usuarioId);
  if (!u || Date.parse(c.expiraEm) < Date.now() || u.situacao === 'DESATIVADO') {
    return pagina(res, 'Link inválido', `<h1 id="titulo">Este link não vale mais</h1>
<p class="intro">Ele já foi usado, expirou ou foi trocado por um mais novo. Peça um link novo a quem administra o acesso.</p>
<a class="botao" href="/">Ir para o login</a>`, 410);
  }
  return pagina(res, 'Criar sua senha', `<h1 id="titulo">Criar sua senha</h1>
<p class="simulado">Convite simulado: a senha não é guardada. Ao salvar, o usuário fica ativo e já entra.</p>
<p class="intro">Olá, <strong>${esc(u.nome)}</strong>. Defina a senha do seu acesso (${esc(u.email)}).</p>
<form method="post"><label for="senha">Nova senha</label>
<input id="senha" name="senha" type="password" autocomplete="new-password" autofocus>
<button type="submit">Salvar senha</button></form>
<p class="rodape">Este link é pessoal e vale uma vez só.</p>`);
}

function entrar(res, face, usuarioId) {
  const token = randomUUID();
  sessoes.set(token, usuarioId);
  if (face === 'time') {
    const u = usuariosDoTime.find((x) => x.id === usuarioId);
    if (u) u.ultimoAcessoEm = agora();
  }
  redirecionar(res, '/', { 'set-cookie': `${COOKIE[face]}=${token}; Path=/; HttpOnly; SameSite=Lax` });
}

/** Rotas do login simulado. Devolve true se tratou a requisição. */
export async function rotasDeSessao(req, res, face, empresas) {
  const p = new URL(req.url, 'http://localhost').pathname;
  let m;
  if (p === '/mock/login.css') return estatico(res, 'css/login.css', 'text/css'), true;
  if (p === '/mock/logo-performa.png') return estatico(res, 'img/logo-performa.png', 'image/png'), true;
  if (p.startsWith('/oauth2/authorization/') || p === '/login') return telaDeLogin(res, face, empresas), true;
  if (p === '/mock/entrar' && req.method === 'POST') {
    const id = (await lerFormulario(req)).get('usuarioId');
    const lista = face === 'time' ? usuariosDoTime.filter((u) => u.situacao === 'ATIVO') : usuariosDoCliente;
    if (!lista.some((u) => u.id === id)) {
      return telaDeLogin(res, face, empresas, '<div class="alerta" role="alert">Este usuário não pode entrar agora.</div>'), true;
    }
    return entrar(res, face, id), true;
  }
  if (p === '/logout') {
    sessoes.delete(cookie(req, COOKIE[face]));
    res.writeHead(200, { location: '/', 'set-cookie': `${COOKIE[face]}=; Path=/; Max-Age=0` });
    return res.end(), true;
  }
  if ((m = p.match(/^\/convite\/([0-9a-f]+)$/))) {
    if (face !== 'time') return pagina(res, 'Link inválido', '<h1 id="titulo">Abra o convite no Service Manager</h1>', 404), true;
    if (req.method === 'POST') {
      const c = convites.get(m[1]);
      const u = c && usuariosDoTime.find((x) => x.id === c.usuarioId);
      if (!u || Date.parse(c.expiraEm) < Date.now() || u.situacao === 'DESATIVADO') return telaDoConvite(res, m[1]), true;
      convites.delete(m[1]);
      comSenha.add(u.id);
      Object.assign(u, { situacao: 'ATIVO', conviteExpiraEm: null });
      return entrar(res, face, u.id), true;
    }
    return telaDoConvite(res, m[1]), true;
  }
  return false;
}
