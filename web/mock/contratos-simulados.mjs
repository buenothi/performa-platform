// Modelos e contratos da API simulada. A prévia aqui é uma imitação simples do motor de verdade (Handlebars na
// Core API): troca as variáveis por valores, repete {{#each itens}} e mostra [nome] para o que não conhece.
import { randomUUID } from 'node:crypto';
import { arquivoGuardado } from './configuracoes-simuladas.mjs';

const agora = () => new Date().toISOString();
const hojeIso = () => new Date().toISOString().slice(0, 10);

const MOEDA = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const dataBr = (iso) => (iso ? iso.slice(0, 10).split('-').reverse().join('/') : '');
const docBr = (d = '') =>
  d.length === 14 ? d.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5')
    : d.replace(/^(\d{3})(\d{3})(\d{3})(\d{2})$/, '$1.$2.$3-$4');

const v = (nome, descricao, grupo, obrigatoria, exemplo) => ({ nome, descricao, grupo, obrigatoria, exemplo });
const VARIAVEIS = [
  v('empresa.razao_social', 'Razão social (ou nome, se pessoa física)', 'Empresa', true, 'Clínica Exemplo Ltda'),
  v('empresa.nome_fantasia', 'Nome fantasia', 'Empresa', false, 'Clínica Exemplo'),
  v('empresa.documento', 'CNPJ ou CPF, só dígitos (use {{documento empresa.documento}})', 'Empresa', true, '11222333000181'),
  v('empresa.tipo_pessoa', 'PJ ou PF', 'Empresa', true, 'PJ'),
  v('empresa.inscricao_estadual', 'Inscrição estadual', 'Empresa', false, null),
  v('empresa.inscricao_municipal', 'Inscrição municipal', 'Empresa', false, '123456'),
  v('empresa.endereco.completo', 'Endereço da sede em uma linha', 'Empresa', true, 'Rua das Flores, 100, Centro, São Paulo/SP, CEP 01001-000'),
  v('empresa.endereco.logradouro', 'Logradouro da sede', 'Empresa', true, 'Rua das Flores'),
  v('empresa.endereco.numero', 'Número da sede', 'Empresa', true, '100'),
  v('empresa.endereco.complemento', 'Complemento da sede', 'Empresa', false, null),
  v('empresa.endereco.bairro', 'Bairro da sede', 'Empresa', false, 'Centro'),
  v('empresa.endereco.municipio', 'Município da sede', 'Empresa', true, 'São Paulo'),
  v('empresa.endereco.uf', 'UF da sede', 'Empresa', true, 'SP'),
  v('empresa.endereco.cep', 'CEP da sede, só dígitos', 'Empresa', true, '01001000'),
  v('signatario.nome', 'Nome de quem assina pela empresa', 'Signatário', true, 'Carla Souza'),
  v('signatario.cpf', 'CPF do signatário, só dígitos', 'Signatário', false, '12345678909'),
  v('signatario.email', 'E-mail do signatário', 'Signatário', false, 'carla@exemplo.com.br'),
  v('signatario.cargo', 'Cargo do signatário', 'Signatário', false, 'Sócia administradora'),
  v('contrato.numero', 'Número do contrato (PC-2026-0001)', 'Contrato', true, 'PC-2026-0001'),
  v('contrato.vigencia_inicio', 'Início da vigência', 'Contrato', true, '2027-01-01'),
  v('contrato.vigencia_fim', 'Fim da vigência (início + meses)', 'Contrato', true, '2027-12-31'),
  v('contrato.vigencia_meses', 'Vigência em meses', 'Contrato', true, 12),
  v('contrato.renovacao_automatica', 'Renova sozinho no fim da vigência (sim ou não)', 'Contrato', true, 'sim'),
  v('contrato.indice_reajuste', 'Índice de reajuste anual (IPCA ou IGP-M)', 'Contrato', true, 'IPCA'),
  v('contrato.aviso_previo_dias', 'Aviso prévio para encerrar, em dias', 'Contrato', true, 30),
  v('contrato.fidelidade_meses', 'Fidelidade em meses (vazio se não houver)', 'Contrato', false, null),
  v('contrato.valor_mensal_total', 'Soma mensal dos itens', 'Contrato', true, 1250),
  v('contrato.valor_implantacao_total', 'Soma da implantação dos itens', 'Contrato', true, 500),
  v('performa.razao_social', 'Razão social da Performa', 'Performa', true, 'Performa Cloud'),
  v('performa.documento', 'CNPJ da Performa, só dígitos', 'Performa', true, '11222333000181'),
  v('performa.endereco', 'Endereço da Performa em uma linha', 'Performa', true, 'Av. Paulista, 1000, São Paulo/SP'),
  v('hoje', 'Data de geração do documento', 'Documento', true, hojeIso()),
];
const CAMPOS_DO_ITEM = [
  v('descricao', 'Descrição do item', 'Lista de itens', true, 'Plano Essencial (por usuário)'),
  v('quantidade', 'Quantidade', 'Lista de itens', true, 10),
  v('valor_unitario', 'Valor mensal por unidade', 'Lista de itens', true, 125),
  v('valor_mensal', 'Quantidade × valor unitário', 'Lista de itens', true, 1250),
  v('valor_implantacao', 'Valor de implantação do item', 'Lista de itens', false, 500),
];
const FUNCOES = [
  { nome: 'moeda', exemplo: '{{moeda contrato.valor_mensal_total}}', resultado: 'R$ 1.250,00' },
  { nome: 'documento', exemplo: '{{documento empresa.documento}}', resultado: '11.222.333/0001-81' },
  { nome: 'data', exemplo: '{{data contrato.vigencia_inicio}}', resultado: '01/01/2027' },
  { nome: 'if', exemplo: '{{#if contrato.fidelidade_meses}}...{{/if}}', resultado: 'trecho só se houver valor' },
  { nome: 'each', exemplo: '{{#each itens}}{{descricao}}{{/each}}', resultado: 'repete para cada item' },
  { nome: 'manual', exemplo: '{{manual.clausula_especial}}', resultado: 'campo preenchido em cada contrato' },
];
const catalogo = () => ({
  variaveis: VARIAVEIS.map(({ exemplo, ...x }) => x),
  camposDoItem: CAMPOS_DO_ITEM.map(({ exemplo, ...x }) => x),
  funcoes: FUNCOES,
});

const HELPERS = {
  moeda: (x) => (x == null || x === '' ? '' : MOEDA.format(Number(x))),
  documento: (x) => docBr(String(x ?? '')),
  cnpj: (x) => docBr(String(x ?? '')),
  cpf: (x) => docBr(String(x ?? '')),
  cep: (x) => String(x ?? '').replace(/^(\d{5})(\d{3})$/, '$1-$2'),
  data: (x) => dataBr(x),
  data_extenso: (x) => dataBr(x),
  extenso: (x) => HELPERS.moeda(x),
  numero_extenso: (x) => String(x ?? ''),
};

const escapar = (s) => String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]);

/** Renderização aproximada: {{#each itens}}, {{#if x}}, {{helper x}} e {{x}}. */
function renderizar(corpo, dados) {
  const valor = (nome, ctx) => (nome in ctx ? ctx[nome] : nome.startsWith('this.') ? ctx[nome.slice(5)] : dados[nome]);
  const simples = (texto, ctx) =>
    texto
      .replace(/\{\{#if ([\w.]+)\}\}([\s\S]*?)\{\{\/if\}\}/g, (_, n, dentro) => (valor(n, ctx) ? dentro : ''))
      .replace(/\{\{(?:(\w+) )?([\w.]+)\}\}/g, (_, helper, nome) => {
        const x = valor(nome, ctx);
        if (x === undefined) return `[${nome}]`;
        return escapar(helper && HELPERS[helper] ? HELPERS[helper](x) : (x ?? ''));
      });
  return corpo
    .replace(/\{\{#each itens\}\}([\s\S]*?)\{\{\/each\}\}/g, (_, dentro) => (dados.itens ?? []).map((i) => simples(dentro, i)).join(''))
    .replace(/[\s\S]*/, (resto) => simples(resto, {}))
    .replace(/<script[\s\S]*?<\/script>/gi, '');
}

const referencias = (corpo) => [...corpo.matchAll(/\{\{[#/]?(?:\w+ )?([\w.]+)\}\}/g)].map((m) => m[1]);
const desconhecidas = (corpo) => {
  const conhecidas = new Set([...VARIAVEIS, ...CAMPOS_DO_ITEM].map((x) => x.nome));
  return [...new Set(referencias(corpo))].filter((r) =>
    !conhecidas.has(r) && !conhecidas.has(r.replace(/^this\./, '')) && !r.startsWith('manual.') &&
    !['itens', 'if', 'each'].includes(r));
};
const manuais = (corpo) => [...new Set(referencias(corpo).filter((r) => r.startsWith('manual.')).map((r) => r.slice(7)))];

function exemplo(corpo) {
  const dados = Object.fromEntries(VARIAVEIS.map((x) => [x.nome, x.exemplo]));
  dados.itens = [Object.fromEntries(CAMPOS_DO_ITEM.map((x) => [x.nome, x.exemplo]))];
  for (const m of manuais(corpo)) dados[`manual.${m}`] = `[${m}]`;
  return dados;
}

function documentoHtml(titulo, corpo) {
  return `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><title>${escapar(titulo)}</title>
<style>body{font:11pt/1.5 Georgia,serif;max-width:720px;margin:32px auto;padding:0 16px;color:#222}table{width:100%;border-collapse:collapse}td,th{border-bottom:1px solid #ccc;padding:4px}</style>
</head><body>${corpo}</body></html>`;
}

// ---- dados iniciais --------------------------------------------------------------------------------------------

const CORPO_INICIAL = `<h1>Contrato de Prestação de Serviços nº {{contrato.numero}}</h1>
<p><strong>CONTRATANTE:</strong> {{empresa.razao_social}}, inscrita sob o nº {{documento empresa.documento}}, com sede em {{empresa.endereco.completo}}, neste ato representada por {{signatario.nome}}.</p>
<p><strong>CONTRATADA:</strong> {{performa.razao_social}}, CNPJ {{documento performa.documento}}, com sede em {{performa.endereco}}.</p>
<h2>1. Objeto</h2>
<table><thead><tr><th>Serviço</th><th>Qtd.</th><th>Mensal</th></tr></thead><tbody>
{{#each itens}}<tr><td>{{descricao}}</td><td>{{quantidade}}</td><td>{{moeda valor_mensal}}</td></tr>{{/each}}
</tbody></table>
<p>Valor mensal total: <strong>{{moeda contrato.valor_mensal_total}}</strong>.</p>
<h2>2. Vigência</h2>
<p>{{contrato.vigencia_meses}} meses a partir de {{data contrato.vigencia_inicio}}, reajuste anual pelo {{contrato.indice_reajuste}}.</p>
<h2>3. Implantação</h2>
<p>Prazo de implantação: {{manual.prazo_implantacao}}.</p>
<p>São Paulo, {{data_extenso hoje}}.</p>`;

let seqModelo = 1;
const modelos = [
  {
    id: 'm1', nome: 'Prestação de serviços gerenciados', descricao: 'Modelo padrão para clientes de serviços gerenciados.',
    corpo: CORPO_INICIAL, rascunho: null,
    versoes: [{ id: 'mv1', numero: 1, publicadaEm: new Date(Date.now() - 5 * 86_400_000).toISOString(), corpo: CORPO_INICIAL,
      variaveisManuais: manuais(CORPO_INICIAL) }],
    atualizadoEm: agora(), versao: 1,
  },
];

const resumoModelo = (m) => ({
  id: m.id, nome: m.nome, descricao: m.descricao, versaoPublicada: m.versoes.at(-1)?.numero ?? null,
  publicadaEm: m.versoes.at(-1)?.publicadaEm ?? null, temRascunho: m.rascunho !== null, atualizadoEm: m.atualizadoEm,
});
const docModelo = (m) => ({
  id: m.id, nome: m.nome, descricao: m.descricao, corpo: m.rascunho ?? m.corpo, temRascunho: m.rascunho !== null,
  versoes: m.versoes.map(({ corpo, ...x }) => x).reverse(), atualizadoEm: m.atualizadoEm, versao: m.versao,
});

const diasAtras = (d) => new Date(Date.now() - d * 86_400_000).toISOString();

let seqNumero = 1;
const contratos = [];

function novoContrato(empresaId, dados, status = 'RASCUNHO') {
  const c = {
    id: randomUUID(), empresaId, numero: `PC-2026-${String(seqNumero++).padStart(4, '0')}`, status,
    modeloId: dados.modeloId, versaoModelo: modelos.find((m) => m.id === dados.modeloId)?.versoes.at(-1)?.numero ?? 1,
    signatarioId: dados.signatarioId ?? null, vigenciaInicio: dados.vigenciaInicio ?? null,
    vigenciaMeses: dados.vigenciaMeses ?? 12, renovacaoAutomatica: dados.renovacaoAutomatica ?? true,
    indiceReajuste: dados.indiceReajuste ?? 'IPCA', avisoPrevioDias: dados.avisoPrevioDias ?? 30,
    fidelidadeMeses: dados.fidelidadeMeses ?? null, itens: dados.itens ?? [], variaveisManuais: dados.variaveisManuais ?? {},
    documento: null, ativadoEm: null, historico: [], criadoEm: agora(), atualizadoEm: agora(), versao: 0,
  };
  c.historico.push({ de: null, para: status, motivo: null, atorTipo: 'OPERADOR', em: agora() });
  return c;
}

function exemplosIniciais() {
  // Sorriso Pleno (e2): rascunho pronto para enviar. Silva & Moraes (e1, a empresa do Smart Cloud): aguardando aceite.
  const itens = [{ descricao: 'Plano Essencial (por usuário)', quantidade: 15, valorUnitario: 89.9, valorImplantacao: 450 }];
  contratos.push(novoContrato('e2', { modeloId: 'm1', vigenciaInicio: '2027-01-01', itens, variaveisManuais: { prazo_implantacao: '15 dias' } }));
  const aguardando = novoContrato('e1', { modeloId: 'm1', vigenciaInicio: '2027-01-01', itens, variaveisManuais: { prazo_implantacao: '10 dias' } });
  enviar(aguardando);
  // Enviado há 11 dias, para aparecer como atrasado no painel.
  aguardando.historico.at(-1).em = diasAtras(11);
  contratos.push(aguardando);
  // Clientes ativos (Beta e Delta), para a receita na aba Números do painel.
  for (const [empresaId, usuarios, dias] of [['e4', 12, 20], ['e7', 40, 75]]) {
    const ativo = novoContrato(empresaId, { modeloId: 'm1', vigenciaInicio: diasAtras(dias).slice(0, 10), variaveisManuais: { prazo_implantacao: '10 dias' },
      itens: [{ descricao: 'Plano Essencial (por usuário)', quantidade: usuarios, valorUnitario: 89.9, valorImplantacao: 450 }] });
    ativo.status = 'ATIVO';
    ativo.ativadoEm = diasAtras(dias);
    ativo.historico.push({ de: 'RASCUNHO', para: 'ATIVO', motivo: null, atorTipo: 'SISTEMA', em: diasAtras(dias) });
    contratos.push(ativo);
  }
}

/** Mesma forma de Contratos.resumosParaOPainel da Core API. */
export function resumosParaOPainel() {
  return contratos
    .filter((c) => ['AGUARDANDO_ASSINATURA', 'ASSINADO', 'ATIVO'].includes(c.status))
    .map((c) => {
      const t = totais(c);
      const desde = c.historico.filter((h) => h.para === c.status).at(-1)?.em ?? c.atualizadoEm;
      return { id: c.id, empresaId: c.empresaId, numero: c.numero, status: c.status, desde, vigenciaInicio: c.vigenciaInicio,
        valorMensal: t.valorMensalTotal, valorImplantacao: t.valorImplantacaoTotal, ativadoEm: c.ativadoEm };
    });
}

// ---- regras simuladas ------------------------------------------------------------------------------------------

const totais = (c) => {
  const itens = c.itens.map((i) => ({ ...i, valorMensal: Math.round(i.quantidade * i.valorUnitario * 100) / 100 }));
  return {
    itens,
    valorMensalTotal: itens.reduce((s, i) => s + i.valorMensal, 0),
    valorImplantacaoTotal: itens.reduce((s, i) => s + (i.valorImplantacao ?? 0), 0),
  };
};

function fimDaVigencia(c) {
  if (!c.vigenciaInicio) return null;
  const d = new Date(`${c.vigenciaInicio}T12:00:00`);
  d.setMonth(d.getMonth() + c.vigenciaMeses);
  d.setDate(d.getDate() - 1);
  return d.toISOString().slice(0, 10);
}

function resposta(c, ctx, paraCliente = false) {
  const m = modelos.find((x) => x.id === c.modeloId);
  const versao = m?.versoes.find((x) => x.numero === c.versaoModelo);
  return {
    id: c.id, empresaId: c.empresaId, numero: c.numero, status: c.status,
    modelo: paraCliente || !m ? null : { id: m.id, nome: m.nome, versao: c.versaoModelo, variaveisManuais: versao?.variaveisManuais ?? [] },
    signatarioId: c.signatarioId, vigenciaInicio: c.vigenciaInicio, vigenciaFim: fimDaVigencia(c), vigenciaMeses: c.vigenciaMeses,
    renovacaoAutomatica: c.renovacaoAutomatica, indiceReajuste: c.indiceReajuste, avisoPrevioDias: c.avisoPrevioDias,
    fidelidadeMeses: c.fidelidadeMeses, ...totais(c), variaveisManuais: c.variaveisManuais, documento: c.documento,
    ativadoEm: c.ativadoEm, historico: c.historico, criadoEm: c.criadoEm, atualizadoEm: c.atualizadoEm, versao: c.versao,
  };
}

const resumo = (c, ctx) => ({
  id: c.id, empresaId: c.empresaId, empresa: ctx.empresas.find((e) => e.id === c.empresaId)?.razaoSocial ?? null,
  numero: c.numero, status: c.status, vigenciaInicio: c.vigenciaInicio, valorMensalTotal: totais(c).valorMensalTotal,
  atualizadoEm: c.atualizadoEm,
});

function dadosDoContrato(c, ctx) {
  const e = ctx.empresas.find((x) => x.id === c.empresaId);
  const s = ctx.contatos.find((x) => x.id === c.signatarioId) ?? ctx.contatos.find((x) => x.empresaId === c.empresaId && x.papeis.includes('SIGNATARIO'));
  const sede = e?.enderecos.find((x) => x.tipo === 'SEDE');
  const t = totais(c);
  const dados = Object.fromEntries(VARIAVEIS.filter((x) => x.grupo === 'Performa').map((x) => [x.nome, x.exemplo]));
  Object.assign(dados, {
    'empresa.razao_social': e?.razaoSocial, 'empresa.nome_fantasia': e?.nomeFantasia, 'empresa.documento': e?.documento,
    'empresa.tipo_pessoa': e?.tipoPessoa, 'empresa.inscricao_estadual': e?.inscricaoEstadual, 'empresa.inscricao_municipal': e?.inscricaoMunicipal,
    'empresa.endereco.completo': sede ? `${sede.logradouro}, ${sede.numero}, ${sede.bairro}, ${sede.municipio}/${sede.uf}` : null,
    'signatario.nome': s?.nome ?? null, 'signatario.cpf': s?.cpf ?? null, 'signatario.email': s?.email ?? null, 'signatario.cargo': s?.cargo ?? null,
    'contrato.numero': c.numero, 'contrato.vigencia_inicio': c.vigenciaInicio, 'contrato.vigencia_fim': fimDaVigencia(c),
    'contrato.vigencia_meses': c.vigenciaMeses, 'contrato.renovacao_automatica': c.renovacaoAutomatica ? 'sim' : 'não',
    'contrato.indice_reajuste': c.indiceReajuste === 'IGPM' ? 'IGP-M' : 'IPCA', 'contrato.aviso_previo_dias': c.avisoPrevioDias,
    'contrato.fidelidade_meses': c.fidelidadeMeses, 'contrato.valor_mensal_total': t.valorMensalTotal,
    'contrato.valor_implantacao_total': t.valorImplantacaoTotal, hoje: hojeIso(),
    itens: t.itens.map((i) => ({ descricao: i.descricao, quantidade: i.quantidade, valor_unitario: i.valorUnitario, valor_mensal: i.valorMensal, valor_implantacao: i.valorImplantacao })),
  });
  for (const [k, val] of Object.entries(c.variaveisManuais)) dados[`manual.${k}`] = val;
  const pendencias = [];
  if (!s) pendencias.push('Escolha quem assina pela empresa (contato com papel Signatário)');
  if (!c.vigenciaInicio) pendencias.push('Sem valor: início da vigência');
  if (!c.itens.length) pendencias.push('Inclua ao menos um item');
  const m = modelos.find((x) => x.id === c.modeloId);
  for (const n of m?.versoes.find((x) => x.numero === c.versaoModelo)?.variaveisManuais ?? []) {
    if (!c.variaveisManuais[n]) pendencias.push(`Sem valor: ${n}`);
  }
  return { dados, pendencias, corpo: m?.versoes.find((x) => x.numero === c.versaoModelo)?.corpo ?? '' };
}

function enviar(c, ctx = null) {
  c.documento = { hashSha256: randomUUID().replace(/-/g, '').repeat(2), geradoEm: agora(), tamanho: 48_213,
    provedorAssinatura: 'ACEITE_SIMPLES', aceite: null };
  arquivoGuardado(); // o PDF vai para o destino de Configurações > Armazenamento
  mudar(c, 'AGUARDANDO_ASSINATURA', null, 'OPERADOR');
}

function mudar(c, para, motivo, atorTipo) {
  c.historico.push({ de: c.status, para, motivo, atorTipo, em: agora() });
  Object.assign(c, { status: para, atualizadoEm: agora(), versao: c.versao + 1 });
}

function problema422(res, json, pendencias) {
  res.writeHead(422, { 'content-type': 'application/problem+json' });
  res.end(JSON.stringify({ status: 422, detail: 'O contrato tem pendências.', pendencias }));
}

// ---- rotas -----------------------------------------------------------------------------------------------------

/** Devolve true se tratou a rota. ctx: { empresas, contatos, registrar, json, problema, res, req, corpo, ator, url }. */
/** Status dos contratos em andamento de cada empresa, para o painel do time. */
export function contratosEmAndamento() {
  const mapa = {};
  for (const c of contratos) {
    if (['RASCUNHO', 'AGUARDANDO_ASSINATURA', 'ASSINADO'].includes(c.status)) (mapa[c.empresaId] ??= new Set()).add(c.status);
  }
  return mapa;
}

export function rotasDeContratos(ctx) {
  const { req, res, corpo, ator, json, problema } = ctx;
  const p = ctx.url.pathname;
  const metodo = req.method;
  let m;

  if (ator.tenantType === 'CLIENTE') {
    if (!(m = p.match(/^\/api\/v1\/minha-empresa\/contratos\/?([^/]*)(\/.*)?$/))) return false;
    const meus = contratos.filter((c) => c.empresaId === ator.tenantId && c.status !== 'RASCUNHO');
    if (!m[1]) return json(res, meus.map((c) => resumo(c, ctx))), true;
    const c = meus.find((x) => x.id === m[1]);
    if (!c) return problema(res, 404, 'Contrato não encontrado.'), true;
    const resto = m[2] ?? '';
    if (!resto) return json(res, resposta(c, ctx, true)), true;
    if (resto === '/documento.pdf') return pdfSimulado(res, c, ctx), true;
    if (c.status !== 'AGUARDANDO_ASSINATURA') return problema(res, 409, 'Este contrato não está aguardando assinatura.'), true;
    if (resto === '/acoes/aceitar') {
      if (corpo?.hashSha256 !== c.documento.hashSha256) return problema(res, 409, 'O documento mudou. Recarregue a página.'), true;
      c.documento = { ...c.documento, aceite: { em: agora(), usuarioId: ator.usuarioId, ip: '127.0.0.1' } };
      mudar(c, 'ASSINADO', null, 'CLIENTE');
      if (c.vigenciaInicio && c.vigenciaInicio <= hojeIso()) ativar(c, ctx);
      ctx.registrar(c.empresaId, `CONTRATO_${c.status}`, 'contrato', c.id, ator, { numero: c.numero });
      return json(res, resposta(c, ctx, true)), true;
    }
    if (resto === '/acoes/recusar') {
      c.documento = null;
      mudar(c, 'RASCUNHO', `Cliente pediu ajustes: ${corpo?.motivo ?? ''}`, 'CLIENTE');
      ctx.registrar(c.empresaId, 'CONTRATO_RASCUNHO', 'contrato', c.id, ator, { numero: c.numero });
      return json(res, resposta(c, ctx, true)), true;
    }
    return false;
  }

  // Modelos
  if (p === '/api/v1/modelos/variaveis') return json(res, catalogo()), true;
  if (p === '/api/v1/modelos/pre-visualizacao') {
    const erradas = desconhecidas(corpo.corpo);
    return json(res, { html: documentoHtml('Prévia', renderizar(corpo.corpo, exemplo(corpo.corpo))),
      pendencias: erradas.map((x) => `Variável desconhecida: {{${x}}}`) }), true;
  }
  if (p === '/api/v1/modelos' && metodo === 'GET') return json(res, modelos.map(resumoModelo)), true;
  if (p === '/api/v1/modelos' && metodo === 'POST') {
    const mo = { id: `m${++seqModelo}`, nome: corpo.nome, descricao: corpo.descricao ?? null, corpo: '', rascunho: corpo.corpo,
      versoes: [], atualizadoEm: agora(), versao: 0 };
    modelos.push(mo);
    return json(res, docModelo(mo), 201), true;
  }
  if ((m = p.match(/^\/api\/v1\/modelos\/([^/]+)(\/acoes\/publicar)?$/))) {
    const mo = modelos.find((x) => x.id === m[1]);
    if (!mo) return problema(res, 404, 'Modelo não encontrado.'), true;
    if (m[2]) {
      if (mo.rascunho === null) return problema(res, 409, 'Não há rascunho para publicar.'), true;
      const erradas = desconhecidas(mo.rascunho);
      if (erradas.length) return problema422(res, json, erradas.map((x) => `Variável desconhecida: {{${x}}}`)), true;
      mo.versoes.push({ id: randomUUID(), numero: mo.versoes.length + 1, publicadaEm: agora(), corpo: mo.rascunho, variaveisManuais: manuais(mo.rascunho) });
      Object.assign(mo, { corpo: mo.rascunho, rascunho: null, atualizadoEm: agora(), versao: mo.versao + 1 });
      return json(res, docModelo(mo)), true;
    }
    if (metodo === 'GET') return json(res, docModelo(mo)), true;
    if (metodo === 'PUT') {
      Object.assign(mo, { nome: corpo.nome, descricao: corpo.descricao ?? null, rascunho: corpo.corpo === mo.corpo ? null : corpo.corpo,
        atualizadoEm: agora(), versao: mo.versao + 1 });
      return json(res, docModelo(mo)), true;
    }
  }

  // Contratos
  if (p === '/api/v1/contratos') {
    const status = ctx.url.searchParams.get('status');
    return json(res, contratos.filter((c) => !status || c.status === status).map((c) => resumo(c, ctx))), true;
  }
  if (!(m = p.match(/^\/api\/v1\/empresas\/([^/]+)\/contratos\/?([^/]*)(\/.*)?$/))) return false;
  const empresaId = m[1];
  if (!m[2] && metodo === 'GET') return json(res, contratos.filter((c) => c.empresaId === empresaId).map((c) => resumo(c, ctx))), true;
  if (!m[2] && metodo === 'POST') {
    const c = novoContrato(empresaId, corpo);
    contratos.push(c);
    ctx.registrar(empresaId, 'CONTRATO_CRIADO', 'contrato', c.id, ator, { numero: c.numero });
    return json(res, resposta(c, ctx), 201), true;
  }
  const c = contratos.find((x) => x.empresaId === empresaId && x.id === m[2]);
  if (!c) return problema(res, 404, 'Contrato não encontrado.'), true;
  const resto = m[3] ?? '';
  if (!resto && metodo === 'GET') return json(res, resposta(c, ctx)), true;
  if (!resto && metodo === 'PUT') {
    if (c.status !== 'RASCUNHO') return problema(res, 409, 'Só um rascunho pode ser editado.'), true;
    const { modeloId, ...dados } = corpo;
    Object.assign(c, dados, { atualizadoEm: agora(), versao: c.versao + 1 });
    if (modeloId && modeloId !== c.modeloId) {
      c.modeloId = modeloId;
      c.versaoModelo = modelos.find((x) => x.id === modeloId)?.versoes.at(-1)?.numero ?? 1;
    }
    return json(res, resposta(c, ctx)), true;
  }
  if (resto === '/pre-visualizacao') {
    const { dados, pendencias, corpo: corpoModelo } = dadosDoContrato(c, ctx);
    return json(res, { html: documentoHtml(c.numero, renderizar(corpoModelo, dados)), pendencias }), true;
  }
  if (resto === '/documento.pdf') return pdfSimulado(res, c, ctx), true;
  const acao = resto.match(/^\/acoes\/([\w-]+)$/)?.[1];
  const transicoes = {
    'enviar-assinatura': ['RASCUNHO'], reabrir: ['AGUARDANDO_ASSINATURA'], cancelar: ['RASCUNHO', 'AGUARDANDO_ASSINATURA'], ativar: ['ASSINADO'],
  };
  if (!acao || !transicoes[acao]) return false;
  if (!transicoes[acao].includes(c.status)) return problema(res, 409, 'Esta ação não vale para a situação atual do contrato.'), true;
  if (acao === 'enviar-assinatura') {
    const { pendencias } = dadosDoContrato(c, ctx);
    if (pendencias.length) return problema422(res, json, pendencias), true;
    enviar(c, ctx);
  }
  if (acao === 'reabrir') { c.documento = null; mudar(c, 'RASCUNHO', corpo?.motivo ?? null, 'OPERADOR'); }
  if (acao === 'cancelar') mudar(c, 'CANCELADO', corpo?.motivo ?? null, 'OPERADOR');
  if (acao === 'ativar') ativar(c, ctx);
  ctx.registrar(empresaId, `CONTRATO_${c.status}`, 'contrato', c.id, ator, { numero: c.numero });
  return json(res, resposta(c, ctx)), true;
}

function ativar(c, ctx) {
  c.ativadoEm = agora();
  mudar(c, 'ATIVO', null, 'SISTEMA');
  const e = ctx.empresas.find((x) => x.id === c.empresaId);
  if (e && e.estagio !== 'ATIVO') Object.assign(e, { estagio: 'ATIVO', atualizadoEm: agora(), versao: e.versao + 1 });
}

/** O "PDF" da simulação é o HTML do contrato: dá para ver o conteúdo sem gerar PDF de verdade. */
function pdfSimulado(res, c, ctx) {
  const { dados, corpo } = dadosDoContrato(c, ctx);
  res.writeHead(200, { 'content-type': 'text/html; charset=utf-8' });
  res.end(documentoHtml(c.numero, `<p style="background:#fff3cd;padding:8px">Simulação: na aplicação real este link abre o PDF.</p>${renderizar(corpo, dados)}`));
}

exemplosIniciais();
