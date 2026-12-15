// Funil de vendas da API simulada (Service Manager > Vendas): leads, tarefas e linha do tempo.
// Imita core-api/.../vendas; os dados ficam em memória até parar o processo.
import { randomUUID } from 'node:crypto';
import { usuarios } from './configuracoes-simuladas.mjs';

const agora = () => new Date().toISOString();
const diasAtras = (d) => new Date(Date.now() - d * 86_400_000).toISOString();
/** Daqui a {@code dias} dias, na hora {@code h} (negativo = no passado). */
const em = (dias, h = 10) => {
  const d = new Date();
  d.setDate(d.getDate() + dias);
  d.setHours(h, 0, 0, 0);
  return d.toISOString();
};

const ROTULO = { NOVO: 'Novo', EM_CONTATO: 'Em contato', QUALIFICADO: 'Qualificado', PROPOSTA: 'Proposta',
  NEGOCIACAO: 'Negociação', GANHO: 'Ganho', PERDIDO: 'Perdido' };
const CANAL = { FACEBOOK: 'Facebook', INSTAGRAM: 'Instagram', LINKEDIN: 'LinkedIn', WHATSAPP: 'WhatsApp', GOOGLE: 'Google',
  SITE: 'site', INDICACAO: 'indicação', EVENTO: 'evento', PROSPECCAO: 'prospecção ativa', OUTRO: 'outro canal' };
const MANUAIS = ['NOTA', 'LIGACAO', 'WHATSAPP', 'EMAIL', 'REUNIAO', 'MENSAGEM_REDE'];

const pessoa = (u) => (u ? { id: u.id, nome: u.nome } : null);
const thiago = () => pessoa(usuarios[0]);
const mariana = () => pessoa(usuarios[1]);

let n = 0;
const lead = (nome, empresa, canal, estagio, diasNoEstagio, o = {}) => ({
  id: `l${++n}`, nome, empresa, documento: null, cargo: null, email: null, telefone: null, whatsapp: null, canal,
  campanha: null, valorEstimado: null, observacoes: null, estagio, estagioDesde: diasAtras(diasNoEstagio),
  motivoPerda: null, responsavel: mariana(), empresaId: null, capturado: false, origem: null,
  criadoEm: diasAtras(diasNoEstagio + 5),
  atualizadoEm: diasAtras(diasNoEstagio), versao: 1, ...o,
});

const leads = [
  lead('Fernanda Lopes', 'Lopes & Associados Advocacia', 'LINKEDIN', 'NOVO', 1,
    { campanha: 'LinkedIn advocacia dez/26', cargo: 'Sócia', email: 'fernanda@lopesadv.com.br', valorEstimado: 1290, capturado: true,
      observacoes: 'Respondeu ao formulário do anúncio: 15 advogados, atendimento por WhatsApp sem controle.' }),
  lead('Bruno Tavares', 'Clínica Vida Plena', 'INSTAGRAM', 'NOVO', 0,
    { campanha: 'Clínicas Instagram', whatsapp: '11977776666', valorEstimado: 690, capturado: true,
      origem: { utmSource: 'instagram', utmMedium: 'bio', utmCampaign: 'Clínicas Instagram', utmContent: 'reels-agenda' } }),
  lead('Paulo Mendes', null, 'WHATSAPP', 'NOVO', 3, { whatsapp: '11966665555', responsavel: thiago() }),
  lead('Larissa Campos', 'Campos Corretora de Seguros', 'FACEBOOK', 'EM_CONTATO', 4,
    { campanha: 'Corretoras Facebook', whatsapp: '19988887777', valorEstimado: 890 }),
  lead('Ricardo Nunes', 'Nunes Contabilidade', 'INDICACAO', 'EM_CONTATO', 9,
    { email: 'ricardo@nunescontabil.com.br', valorEstimado: 1500, responsavel: thiago(),
      observacoes: 'Indicado pela Beta Contábil. Quer automatizar o envio de guias.' }),
  lead('Dra. Helena Prado', 'Odonto Prado', 'GOOGLE', 'QUALIFICADO', 6,
    { telefone: '1133221100', valorEstimado: 790, documento: '11444777000161' }),
  lead('Marcelo Azevedo', 'Azevedo Imóveis', 'LINKEDIN', 'PROPOSTA', 2,
    { campanha: 'LinkedIn advocacia dez/26', valorEstimado: 2100, email: 'marcelo@azevedoimoveis.com.br', cargo: 'Diretor' }),
  lead('Juliana Ferraz', 'Ferraz Advogados', 'EVENTO', 'NEGOCIACAO', 5,
    { valorEstimado: 1890, whatsapp: '11955554444', responsavel: thiago(), documento: '22333444000181' }),
  lead('Gustavo Lima', 'Lima Fisioterapia', 'FACEBOOK', 'GANHO', 3, { valorEstimado: 590, empresaId: 'e9' }),
  lead('Sônia Ribeiro', 'Ribeiro Despachante', 'SITE', 'PERDIDO', 8, { motivoPerda: 'Sem orçamento este ano; retomar em março.' }),
];

const tarefa = (leadId, tipo, titulo, venceEm, o = {}) => ({
  id: randomUUID(), leadId, tipo, titulo, venceEm, responsavel: leads.find((l) => l.id === leadId)?.responsavel ?? null,
  concluidaEm: null, criadoEm: diasAtras(2), ...o,
});
const tarefas = [
  tarefa('l1', 'MENSAGEM_REDE', 'Responder no LinkedIn e pedir telefone', em(0, 16)),
  tarefa('l3', 'WHATSAPP', 'Mandar apresentação em PDF', em(-1, 15)),
  tarefa('l4', 'LIGACAO', 'Ligar para entender o volume de atendimentos', em(-2, 10)),
  tarefa('l5', 'REUNIAO', 'Reunião de diagnóstico', em(2, 14)),
  tarefa('l6', 'EMAIL', 'Enviar estudo de caso de clínica', em(1, 9)),
  tarefa('l7', 'LIGACAO', 'Follow-up da proposta', em(0, 11)),
  tarefa('l8', 'REUNIAO', 'Negociar prazo de implantação', em(3, 15)),
  tarefa('l4', 'WHATSAPP', 'Primeiro contato', diasAtras(5), { concluidaEm: diasAtras(4) }),
];

const interacoes = Object.fromEntries(leads.map((l) => [l.id, [
  { id: randomUUID(), tipo: 'CRIACAO', descricao: l.capturado ? `Lead capturado automaticamente (${CANAL[l.canal]}, campanha ${l.campanha})`
    : `Lead cadastrado (${CANAL[l.canal]})`, autor: l.capturado ? null : l.responsavel, em: l.criadoEm },
]]));
interacoes.l4.unshift(
  { id: randomUUID(), tipo: 'WHATSAPP', descricao: 'Primeiro contato\nRespondeu rápido, pediu valores.', autor: mariana(), em: diasAtras(4) },
  { id: randomUUID(), tipo: 'ESTAGIO', descricao: 'Moveu de Novo para Em contato', autor: mariana(), em: diasAtras(4) },
);
for (const l of leads) interacoes[l.id].sort((a, b) => b.em.localeCompare(a.em));

function anotar(leadId, tipo, descricao, autor) {
  (interacoes[leadId] ??= []).unshift({ id: randomUUID(), tipo, descricao, autor, em: agora() });
}

function comResumo(l) {
  const abertas = tarefas.filter((t) => t.leadId === l.id && !t.concluidaEm).sort((a, b) => a.venceEm.localeCompare(b.venceEm));
  return { ...l, proximaTarefaEm: abertas[0]?.venceEm ?? null, tarefasAbertas: abertas.length,
    tarefasAtrasadas: abertas.filter((t) => t.venceEm < agora()).length };
}

const versaoDe = (req) => Number((req.headers['if-match'] ?? '').replace(/\D/g, ''));

// Rodízio dos leads capturados (Vendas > Captura): a vez é de quem recebeu há mais tempo (ou nunca recebeu).
let rodizio = [
  { ...mariana(), ultimoLeadEm: leads[1].criadoEm },
  { ...thiago(), ultimoLeadEm: leads[0].criadoEm },
];

function rodizioComAVez() {
  const ordem = [...rodizio].sort((a, b) => (a.ultimoLeadEm ?? '').localeCompare(b.ultimoLeadEm ?? ''));
  const proximo = ordem[0]?.id;
  return { participantes: rodizio.map((r) => ({ ...r, proximo: r.id === proximo })) };
}

const CANAL_DO_SOURCE = { instagram: 'INSTAGRAM', ig: 'INSTAGRAM', facebook: 'FACEBOOK', fb: 'FACEBOOK', meta: 'FACEBOOK',
  linkedin: 'LINKEDIN', whatsapp: 'WHATSAPP', wa: 'WHATSAPP', google: 'GOOGLE', youtube: 'GOOGLE' };

/**
 * POST /api/v1/publico/leads (sem login, como no BFF do Smart Cloud). Imita a Core API: campo isca, canal pelo
 * utm_source, lead repetido vira nota, responsável pelo rodízio. Devolve o alerta para a API mandar ao time.
 */
export function receberCaptura(corpo) {
  if (corpo?.website) return { status: 202 };
  if (!corpo?.nome?.trim()) return { status: 400, detail: 'Informe o nome do lead' };
  const whatsapp = (corpo.whatsapp ?? '').replace(/\D/g, '');
  if (!whatsapp) return { status: 400, detail: 'Informe o WhatsApp com DDD' };
  if (whatsapp.length < 10 || whatsapp.length > 13) return { status: 400, detail: 'WhatsApp inválido: use DDD e número' };
  const email = corpo.email?.trim().toLowerCase() || null;
  if (email && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) return { status: 400, detail: 'E-mail inválido' };
  const source = corpo.utmSource?.trim() || null;
  const canal = source ? (CANAL_DO_SOURCE[source.toLowerCase()] ?? 'OUTRO') : 'SITE';
  const origem = [corpo.utmSource, corpo.utmMedium, corpo.utmCampaign, corpo.utmContent].some((x) => x?.trim())
    ? { utmSource: source, utmMedium: corpo.utmMedium || null, utmCampaign: corpo.utmCampaign || null,
        utmContent: corpo.utmContent || null }
    : null;
  const resumo = origem ? Object.values(origem).filter(Boolean).join(' / ') : null;
  const repetido = leads.find((l) => !['GANHO', 'PERDIDO'].includes(l.estagio) &&
    (l.whatsapp === whatsapp || (email && l.email === email)));
  if (repetido) {
    anotar(repetido.id, 'NOTA', `Preencheu o formulário de novo (${CANAL[canal]}${resumo ? `, ${resumo}` : ''})`, null);
    return { status: 202, alerta: ['LEAD_RECEBIDO', `Lead voltou: ${repetido.nome}`, `Preencheu o formulário de novo (${CANAL[canal]}).`] };
  }
  const vez = rodizioComAVez().participantes.find((r) => r.proximo);
  if (vez) rodizio.find((r) => r.id === vez.id).ultimoLeadEm = agora();
  const l = lead(corpo.nome.trim(), corpo.empresa?.trim() || null, canal, 'NOVO', 0, {
    id: `l${++n}`, whatsapp, email, campanha: origem?.utmCampaign ?? null, capturado: true, origem,
    responsavel: vez ? { id: vez.id, nome: vez.nome } : null, criadoEm: agora(), estagioDesde: agora(),
    atualizadoEm: agora(), versao: 0 });
  leads.unshift(l);
  interacoes[l.id] = [];
  anotar(l.id, 'CRIACAO', `Lead capturado automaticamente (${CANAL[canal]}${l.campanha ? `, campanha ${l.campanha}` : ''})` +
    `${resumo ? `. Origem: ${resumo}` : ''}${vez ? `. Responsável pelo rodízio: ${vez.nome}` : ''}`, null);
  return { status: 202, alerta: ['LEAD_RECEBIDO', `Lead novo: ${l.nome}`,
    `Veio por ${CANAL[canal]}. ${vez ? `Responsável: ${vez.nome}.` : 'Ninguém no rodízio: escolha um responsável.'}`] };
}

/** Atende /api/v1/vendas/** e /api/v1/usuarios/time. Devolve true se a rota for daqui. */
export function rotasDeVendas({ req, res, corpo, ator, url, json, problema, empresas }) {
  const p = url.pathname;
  const autor = { id: ator.usuarioId, nome: ator.nome };
  if (p === '/api/v1/usuarios/time' && req.method === 'GET') {
    return json(res, usuarios.filter((u) => u.situacao !== 'DESATIVADO').map(pessoa)), true;
  }
  if (!p.startsWith('/api/v1/vendas/')) return false;
  let m;

  if (p === '/api/v1/vendas/rodizio' && req.method === 'GET') return json(res, rodizioComAVez()), true;
  if (p === '/api/v1/vendas/rodizio' && req.method === 'PUT') {
    const antes = Object.fromEntries(rodizio.map((r) => [r.id, r.ultimoLeadEm]));
    const vistos = new Set();
    rodizio = (corpo?.participantes ?? []).filter((x) => x?.id && !vistos.has(x.id) && vistos.add(x.id))
      .map((x) => ({ id: x.id, nome: x.nome ?? null, ultimoLeadEm: antes[x.id] ?? null }));
    return json(res, rodizioComAVez()), true;
  }

  if (p === '/api/v1/vendas/leads' && req.method === 'GET') {
    const busca = (url.searchParams.get('busca') ?? '').toLowerCase();
    const canal = url.searchParams.get('canal');
    let resp = url.searchParams.get('responsavel');
    if (resp === 'eu') resp = ator.usuarioId;
    return json(res, leads.filter((l) => (!canal || l.canal === canal) && (!resp || l.responsavel?.id === resp) &&
      (!busca || [l.nome, l.empresa, l.email, l.campanha].some((x) => (x ?? '').toLowerCase().includes(busca))))
      .map(comResumo)), true;
  }
  if (p === '/api/v1/vendas/leads' && req.method === 'POST') {
    if (!corpo?.nome?.trim()) return problema(res, 400, 'Informe o nome do lead'), true;
    if (!corpo.canal) return problema(res, 400, 'Informe o canal de origem do lead'), true;
    const { responsavelId, responsavelNome, ...dados } = corpo;
    const l = lead(corpo.nome.trim(), null, corpo.canal, 'NOVO', 0, { ...dados, id: `l${++n}`, criadoEm: agora(),
      estagioDesde: agora(), atualizadoEm: agora(), versao: 0,
      responsavel: responsavelId ? { id: responsavelId, nome: responsavelNome } : autor });
    leads.unshift(l);
    interacoes[l.id] = [];
    anotar(l.id, 'CRIACAO', `Lead cadastrado (${CANAL[l.canal]})`, autor);
    return json(res, comResumo(l), 201), true;
  }
  if ((m = p.match(/^\/api\/v1\/vendas\/leads\/([^/]+)(\/.*)?$/))) {
    const l = leads.find((x) => x.id === m[1]);
    if (!l) return problema(res, 404, 'Lead não encontrado'), true;
    const resto = m[2] ?? '';
    if (!resto && req.method === 'GET') return json(res, comResumo(l)), true;
    if (!resto && req.method === 'PUT') {
      if (versaoDe(req) !== l.versao) return problema(res, 412, 'Versão desatualizada'), true;
      const { responsavelId, responsavelNome, ...dados } = corpo;
      const antes = l.responsavel?.id ?? null;
      Object.assign(l, dados, { responsavel: responsavelId ? { id: responsavelId, nome: responsavelNome } : null,
        atualizadoEm: agora(), versao: l.versao + 1 });
      if (antes !== (responsavelId ?? null)) anotar(l.id, 'NOTA', responsavelId ? `Responsável: ${responsavelNome}` : 'Lead ficou sem responsável', autor);
      return json(res, comResumo(l)), true;
    }
    if (resto === '/acoes/mover') {
      if (versaoDe(req) !== l.versao) return problema(res, 412, 'Versão desatualizada'), true;
      if (l.empresaId) return problema(res, 409, 'Este lead já virou empresa e fica como Ganho'), true;
      if (corpo.estagio === 'PERDIDO' && !corpo.motivo?.trim()) return problema(res, 400, 'Informe o motivo'), true;
      const de = l.estagio;
      if (de === corpo.estagio) return json(res, comResumo(l)), true;
      Object.assign(l, { estagio: corpo.estagio, estagioDesde: agora(), motivoPerda: corpo.estagio === 'PERDIDO' ? corpo.motivo.trim() : null,
        atualizadoEm: agora(), versao: l.versao + 1 });
      anotar(l.id, 'ESTAGIO', `Moveu de ${ROTULO[de]} para ${ROTULO[l.estagio]}${l.motivoPerda ? `. Motivo: ${l.motivoPerda}` : ''}`, autor);
      return json(res, comResumo(l)), true;
    }
    if (resto === '/acoes/converter') {
      const e = empresas.find((x) => x.id === corpo?.empresaId);
      if (!e) return problema(res, 422, 'Empresa não encontrada; cadastre a empresa antes de converter o lead'), true;
      if (l.empresaId) return problema(res, 409, 'Este lead já foi convertido em empresa'), true;
      if (l.estagio === 'PERDIDO') return problema(res, 409, 'Lead perdido não vira empresa: mova-o de volta ao funil antes'), true;
      Object.assign(l, { empresaId: e.id, estagio: 'GANHO', estagioDesde: l.estagio === 'GANHO' ? l.estagioDesde : agora(),
        atualizadoEm: agora(), versao: l.versao + 1 });
      anotar(l.id, 'CONVERSAO', `Virou cliente: ${e.razaoSocial}`, autor);
      return json(res, comResumo(l)), true;
    }
    if (resto === '/interacoes' && req.method === 'GET') return json(res, interacoes[l.id] ?? []), true;
    if (resto === '/interacoes' && req.method === 'POST') {
      if (!MANUAIS.includes(corpo?.tipo)) return problema(res, 400, 'Tipo de interação inválido'), true;
      if (!corpo.descricao?.trim()) return problema(res, 400, 'Informe o que aconteceu'), true;
      anotar(l.id, corpo.tipo, corpo.descricao.trim(), autor);
      return json(res, interacoes[l.id][0], 201), true;
    }
    if (resto === '/tarefas' && req.method === 'GET') {
      return json(res, tarefas.filter((t) => t.leadId === l.id)
        .sort((a, b) => (!!a.concluidaEm - !!b.concluidaEm) || a.venceEm.localeCompare(b.venceEm))), true;
    }
    if (resto === '/tarefas' && req.method === 'POST') {
      if (!corpo?.titulo?.trim()) return problema(res, 400, 'Informe o que fazer'), true;
      const t = { id: randomUUID(), leadId: l.id, tipo: corpo.tipo, titulo: corpo.titulo.trim(), venceEm: corpo.venceEm,
        responsavel: corpo.responsavelId ? { id: corpo.responsavelId, nome: corpo.responsavelNome } : (l.responsavel ?? autor),
        concluidaEm: null, criadoEm: agora(), lead: null };
      tarefas.push(t);
      return json(res, t, 201), true;
    }
  }
  if (p === '/api/v1/vendas/tarefas' && req.method === 'GET') {
    let resp = url.searchParams.get('responsavel');
    if (resp === 'eu') resp = ator.usuarioId;
    return json(res, tarefas.filter((t) => !t.concluidaEm && (!resp || t.responsavel?.id === resp))
      .sort((a, b) => a.venceEm.localeCompare(b.venceEm))
      .map((t) => {
        const l = leads.find((x) => x.id === t.leadId);
        return { ...t, lead: { id: l.id, nome: l.nome, empresa: l.empresa, estagio: l.estagio } };
      })), true;
  }
  if ((m = p.match(/^\/api\/v1\/vendas\/tarefas\/([^/]+)(\/.*)?$/))) {
    const t = tarefas.find((x) => x.id === m[1]);
    if (!t) return problema(res, 404, 'Tarefa não encontrada'), true;
    const resto = m[2] ?? '';
    if (!resto && req.method === 'PUT') {
      if (t.concluidaEm) return problema(res, 409, 'Tarefa concluída não muda; reabra antes'), true;
      Object.assign(t, { tipo: corpo.tipo, titulo: corpo.titulo, venceEm: corpo.venceEm,
        responsavel: corpo.responsavelId ? { id: corpo.responsavelId, nome: corpo.responsavelNome } : null });
      return json(res, t), true;
    }
    if (!resto && req.method === 'DELETE') {
      tarefas.splice(tarefas.indexOf(t), 1);
      return json(res, undefined, 204), true;
    }
    if (resto === '/acoes/concluir') {
      if (t.concluidaEm) return problema(res, 409, 'Esta tarefa já foi concluída'), true;
      t.concluidaEm = agora();
      const tipo = t.tipo === 'OUTRO' ? 'NOTA' : t.tipo;
      anotar(t.leadId, tipo, corpo?.nota?.trim() ? `${t.titulo}\n${corpo.nota.trim()}` : t.titulo, autor);
      return json(res, t), true;
    }
    if (resto === '/acoes/reabrir') {
      t.concluidaEm = null;
      return json(res, t), true;
    }
  }
  return problema(res, 404, `Rota não simulada: ${req.method} ${p}`), true;
}
