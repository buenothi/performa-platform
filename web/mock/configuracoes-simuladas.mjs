// Configurações da API simulada: usuários do time (no sistema real, moram no Auth Server) e dados da Performa.
import { randomUUID } from 'node:crypto';

const agora = () => new Date().toISOString();
const diasAtras = (d) => new Date(Date.now() - d * 86_400_000).toISOString();
const emHoras = (h) => new Date(Date.now() + h * 3_600_000).toISOString();

const PAPEIS = [
  { codigo: 'PERFORMA_ADMIN', descricao: 'Administrador: tudo, inclusive usuários e configurações' },
  { codigo: 'PERFORMA_COMERCIAL', descricao: 'Comercial: empresas, contatos e contratos' },
  { codigo: 'PERFORMA_FINANCEIRO', descricao: 'Financeiro: consulta empresas e contratos' },
  { codigo: 'PERFORMA_JURIDICO', descricao: 'Jurídico: modelos de contrato' },
  { codigo: 'PERFORMA_TECNICO', descricao: 'Técnico: consulta empresas e contratos' },
];
const ordem = (papeis) => PAPEIS.map((p) => p.codigo).filter((c) => papeis.includes(c));

// u-time é o usuário logado no Service Manager simulado.
const usuarios = [
  { id: 'u-time', nome: 'Thiago Bueno', email: 'thiago@performacloud.com.br', papeis: ['PERFORMA_ADMIN'], situacao: 'ATIVO',
    ultimoAcessoEm: diasAtras(0), criadoEm: diasAtras(40), conviteExpiraEm: null },
  { id: randomUUID(), nome: 'Mariana Costa', email: 'mariana@performacloud.com.br', papeis: ['PERFORMA_COMERCIAL'], situacao: 'ATIVO',
    ultimoAcessoEm: diasAtras(1), criadoEm: diasAtras(20), conviteExpiraEm: null },
  { id: randomUUID(), nome: 'Pedro Henrique Alves', email: 'pedro@performacloud.com.br', papeis: ['PERFORMA_TECNICO'], situacao: 'CONVITE_PENDENTE',
    ultimoAcessoEm: null, criadoEm: diasAtras(1), conviteExpiraEm: emHoras(48) },
  { id: randomUUID(), nome: 'Juliana Martins', email: 'juliana@performacloud.com.br', papeis: ['PERFORMA_JURIDICO', 'PERFORMA_FINANCEIRO'],
    situacao: 'DESATIVADO', ultimoAcessoEm: diasAtras(60), criadoEm: diasAtras(90), conviteExpiraEm: null },
];

let dados = { razaoSocial: 'Performa Cloud', nomeFantasia: null, cnpj: null, endereco: null, email: null, telefone: null,
  site: null, versao: 0, salvo: false, atualizadoEm: null, atualizadoPor: null };

const convite = () => ({ url: `http://localhost:9000/convite/${randomUUID().replaceAll('-', '')}`, expiraEm: emHoras(72) });

/** Devolve true se tratou a rota. */
export function rotasDeConfiguracoes({ req, res, corpo, ator, url, json, problema }) {
  const p = url.pathname;
  if (!p.startsWith('/api/v1/usuarios') && !p.startsWith('/api/v1/configuracoes')) return false;
  if (ator.tenantType !== 'OPERADOR') return problema(res, 403, 'Só o time Performa.'), true;
  let m;

  if (p === '/api/v1/configuracoes/dados-da-performa') {
    if (req.method === 'GET') return json(res, dados, 200, { etag: `"${dados.versao}"` }), true;
    if (req.method === 'PUT') {
      if (req.headers['if-match'] !== `"${dados.versao}"`) return problema(res, 412, 'Versão desatualizada.'), true;
      if (!corpo.razaoSocial?.trim()) return problema(res, 400, 'Informe a razão social'), true;
      dados = { ...corpo, cnpj: corpo.cnpj?.replace(/\D/g, '') || null, telefone: corpo.telefone?.replace(/\D/g, '') || null,
        versao: dados.salvo ? dados.versao + 1 : 0, salvo: true, atualizadoEm: agora(), atualizadoPor: ator.usuarioId };
      return json(res, dados, 200, { etag: `"${dados.versao}"` }), true;
    }
  }

  if (p === '/api/v1/usuarios/papeis') return json(res, PAPEIS), true;
  if (p === '/api/v1/usuarios' && req.method === 'GET') {
    return json(res, [...usuarios].sort((a, b) => a.nome.localeCompare(b.nome))), true;
  }
  if (p === '/api/v1/usuarios' && req.method === 'POST') {
    const email = corpo.email.trim().toLowerCase();
    if (usuarios.some((u) => u.email === email)) return problema(res, 409, `Já existe um usuário com o e-mail ${email}`), true;
    const c = convite();
    const u = { id: randomUUID(), nome: corpo.nome, email, papeis: ordem(corpo.papeis), situacao: 'CONVITE_PENDENTE',
      ultimoAcessoEm: null, criadoEm: agora(), conviteExpiraEm: c.expiraEm };
    usuarios.push(u);
    return json(res, { usuario: u, convite: c }, 201), true;
  }
  if ((m = p.match(/^\/api\/v1\/usuarios\/([^/]+)(\/acoes\/[a-z-]+)?$/))) {
    const u = usuarios.find((x) => x.id === m[1]);
    if (!u) return problema(res, 404, 'Usuário não encontrado.'), true;
    const acao = m[2];
    if (!acao && req.method === 'GET') return json(res, u), true;
    if (!acao && req.method === 'PUT') {
      if (u.id === ator.usuarioId && !corpo.papeis.includes('PERFORMA_ADMIN')) {
        return problema(res, 400, 'Você não pode tirar o papel de administrador de você mesmo'), true;
      }
      Object.assign(u, { nome: corpo.nome, papeis: ordem(corpo.papeis) });
      return json(res, u), true;
    }
    if (acao === '/acoes/desativar') {
      if (u.id === ator.usuarioId) return problema(res, 400, 'Você não pode desativar o seu próprio usuário'), true;
      Object.assign(u, { situacao: 'DESATIVADO', conviteExpiraEm: null });
      return json(res, u), true;
    }
    if (acao === '/acoes/reativar') {
      // Simplificação: no sistema real, quem nunca criou a senha volta como convite pendente.
      u.situacao = 'ATIVO';
      return json(res, u), true;
    }
    if (acao === '/acoes/gerar-convite') {
      if (u.situacao === 'DESATIVADO') return problema(res, 400, 'Reative o usuário antes de gerar um link de acesso'), true;
      const c = convite();
      if (u.situacao === 'CONVITE_PENDENTE') u.conviteExpiraEm = c.expiraEm;
      return json(res, { usuario: u, convite: c }), true;
    }
  }
  return problema(res, 404, `Rota não simulada: ${req.method} ${p}`), true;
}
