// Alertas e lembretes da API simulada (no sistema real, módulo notificacoes da Core API). Nada sai daqui: os envios
// só aparecem no histórico de Configurações > Alertas, como se o canal tivesse respondido.
import { randomUUID } from 'node:crypto';
import { integracaoAtiva } from './configuracoes-simuladas.mjs';

const agora = () => new Date().toISOString();
const horasAtras = (h) => new Date(Date.now() - h * 3_600_000).toISOString();
const emHoras = (h) => new Date(Date.now() + h * 3_600_000).toISOString();

const CANAIS = [
  { canal: 'SLACK', nome: 'Slack', exigeDestinatario: false },
  { canal: 'TEAMS', nome: 'Microsoft Teams', exigeDestinatario: false },
  { canal: 'WHATSAPP_OFICIAL', nome: 'WhatsApp oficial', exigeDestinatario: true },
  { canal: 'EVOLUTION', nome: 'WhatsApp (Evolution)', exigeDestinatario: true },
];
const nomeDo = (canal) => CANAIS.find((c) => c.canal === canal)?.nome ?? canal;

/** Mesmo texto do Destino.java: canal e número com o meio escondido. */
function destino(canal, para) {
  const c = CANAIS.find((x) => x.canal === canal);
  if (!c) throw new Error(`Canal desconhecido: ${canal}. Use SLACK, TEAMS, WHATSAPP_OFICIAL ou EVOLUTION`);
  if (!c.exigeDestinatario) return { canal, para: '', descricao: c.nome };
  const v = (para ?? '').trim();
  if (canal === 'EVOLUTION' && v.endsWith('@g.us')) return { canal, para: v, descricao: `${c.nome} grupo` };
  const d = v.replace(/\D/g, '');
  if (d.length < 12 || d.length > 15) throw new Error('WhatsApp: informe o número com DDI e DDD, ex.: 55 11 98765-4321');
  return { canal, para: d, descricao: `${c.nome} +${d.slice(0, 4)}…${d.slice(-4)}` };
}

const regra = (tipo, nome, descricao, diario, diasPadrao, ativa = false, destinos = []) => ({
  tipo, nome, descricao, diario, usaDias: diasPadrao !== null, ativa, dias: diasPadrao, destinos,
  atualizadoEm: ativa ? horasAtras(30) : null, versao: ativa ? 1 : 0,
});
const regras = [
  regra('CONTRATO_ENVIADO', 'Contrato enviado ao cliente', 'Quando um contrato vai para o aceite do cliente.', false, null),
  regra('CONTRATO_ACEITO', 'Cliente aceitou o contrato', 'Quando o cliente aceita um contrato pelo Smart Cloud.', false, null, true, [destino('SLACK')]),
  regra('AJUSTES_PEDIDOS', 'Cliente pediu ajustes', 'Quando o cliente devolve o contrato pedindo ajustes.', false, null),
  regra('CONTRATO_ATIVADO', 'Contrato entrou em vigor', 'Quando um contrato é ativado e a empresa vira cliente ativo.', false, null),
  regra('LEAD_RECEBIDO', 'Lead novo pela captura', 'Quando alguém preenche a página de captura ou chega por um anúncio, com quem ficou no rodízio.', false, null, true, [destino('SLACK')]),
  regra('EMPRESA_SUSPENSA_OU_ENCERRADA', 'Empresa suspensa ou encerrada', 'Quando alguém suspende ou encerra uma empresa, com o motivo.', false, null, true, [destino('SLACK')]),
  regra('ACEITE_ATRASADO', 'Aceite atrasado', 'Contrato esperando o aceite do cliente há mais dias que o limite.', true, 3),
  regra('EMPRESA_PARADA', 'Empresa parada', 'Empresa no ciclo sem nenhuma alteração há mais dias que o limite.', true, 14),
  regra('RESUMO_DIARIO', 'Resumo do dia', 'Às 8h, quantas empresas estão com o cliente e com o time, paradas e aguardando aceite.', true, null, true,
    [destino('SLACK'), destino('EVOLUTION', '5511987654321')]),
];
regras.find((r) => r.tipo === 'RESUMO_DIARIO').usaDias = false;

const envio = (origem, d, titulo, texto, status, o = {}) => ({
  id: randomUUID(), origem, canal: d.canal, destino: d.descricao, titulo, texto, link: null, status, tentativas: status === 'PENDENTE' ? 0 : 1,
  proximaTentativa: null, ultimoErro: null, criadoEm: agora(), enviadoEm: status === 'ENVIADO' ? agora() : null, ...o,
});
const envios = [
  envio('RESUMO_DIARIO', destino('SLACK'), 'Resumo do dia', '4 empresas no ciclo: 2 com o cliente e 2 com o time.', 'ENVIADO', { criadoEm: horasAtras(3) }),
  envio('RESUMO_DIARIO', destino('EVOLUTION', '5511987654321'), 'Resumo do dia', '4 empresas no ciclo: 2 com o cliente e 2 com o time.', 'FALHOU',
    { criadoEm: horasAtras(3), ultimoErro: 'A integração WhatsApp (Evolution) não está ativa. Ligue-a em Configurações > Integrações.' }),
  envio('CONTRATO_ACEITO', destino('SLACK'), 'Contrato 2026/0003 aceito', 'Silva & Moraes Advogados aceitou o contrato 2026/0003.', 'ENVIADO',
    { criadoEm: horasAtras(26) }),
];

const lembretes = [];
let semeado = false;
function semear(empresas) {
  if (semeado || !empresas.length) return;
  semeado = true;
  lembretes.push({ id: randomUUID(), empresaId: empresas[0].id, texto: 'Ligar para o financeiro e confirmar o boleto da implantação',
    quando: emHoras(20), destino: destino('SLACK'), status: 'AGENDADO', criadoPorNome: 'Thiago Bueno', criadoEm: horasAtras(2), disparadoEm: null });
}

/** Alerta de evento (ex.: empresa suspensa): se a regra está ligada, entra no histórico como enviado. */
export function alertar(tipo, titulo, texto) {
  const r = regras.find((x) => x.tipo === tipo);
  if (!r?.ativa) return;
  for (const d of r.destinos) {
    const ok = integracaoAtiva(d.canal);
    envios.unshift(envio(tipo, d, titulo, texto, ok ? 'ENVIADO' : 'FALHOU',
      ok ? {} : { ultimoErro: `A integração ${nomeDo(d.canal)} não está ativa. Ligue-a em Configurações > Integrações.` }));
  }
}

const canais = () => CANAIS.map((c) => ({ ...c, integracaoAtiva: integracaoAtiva(c.canal) }));

/** Devolve true se tratou a rota. */
export function rotasDeNotificacoes({ req, res, corpo, ator, url, json, problema, empresas }) {
  const p = url.pathname;
  if (!p.startsWith('/api/v1/notificacoes')) return false;
  if (ator.tenantType !== 'OPERADOR') return problema(res, 403, 'Só o time Performa.'), true;
  semear(empresas);
  let m;
  try {
    if (p === '/api/v1/notificacoes/canais') return json(res, canais()), true;
    if (p === '/api/v1/notificacoes/alertas' && req.method === 'GET') return json(res, { canais: canais(), regras }), true;
    if ((m = p.match(/^\/api\/v1\/notificacoes\/alertas\/([A-Z_]+)$/)) && req.method === 'PUT') {
      const r = regras.find((x) => x.tipo === m[1]);
      if (!r) return problema(res, 404, `Alerta desconhecido: ${m[1]}`), true;
      if (req.headers['if-match'] !== `"${r.versao}"`) return problema(res, 412, 'Outra pessoa alterou este alerta enquanto você editava. Recarregue e tente de novo.'), true;
      const destinos = (corpo.destinos ?? []).map((d) => destino(d.canal, d.para))
        .filter((d, i, l) => l.findIndex((x) => x.canal === d.canal && x.para === d.para) === i);
      if (corpo.ativa && !destinos.length) return problema(res, 400, 'Para ligar o alerta, escolha pelo menos um destino'), true;
      if (r.usaDias && !(corpo.dias >= 1 && corpo.dias <= 90)) return problema(res, 400, 'O limite de dias vai de 1 a 90'), true;
      Object.assign(r, { ativa: !!corpo.ativa, dias: r.usaDias ? corpo.dias : null, destinos, atualizadoEm: agora(), versao: r.versao + 1 });
      return json(res, r, 200, { etag: `"${r.versao}"` }), true;
    }
    if (p === '/api/v1/notificacoes/teste' && req.method === 'POST') {
      const d = destino(corpo.canal, corpo.para);
      if (!integracaoAtiva(d.canal)) {
        return problema(res, 502, `A integração ${nomeDo(d.canal)} não está ativa. Ligue-a em Configurações > Integrações.`), true;
      }
      envios.unshift(envio('TESTE', d, 'Teste de alerta do Performa Service Manager', 'Mensagem de teste (simulada).', 'ENVIADO'));
      res.writeHead(204).end();
      return true;
    }
    if (p === '/api/v1/notificacoes/envios' && req.method === 'GET') {
      const status = url.searchParams.get('status');
      const limite = Number(url.searchParams.get('limite') ?? 50);
      return json(res, envios.filter((e) => !status || e.status === status).slice(0, limite)), true;
    }
    if ((m = p.match(/^\/api\/v1\/notificacoes\/envios\/([^/]+)\/reenviar$/)) && req.method === 'POST') {
      const e = envios.find((x) => x.id === m[1]);
      if (!e) return problema(res, 404, 'Envio não encontrado'), true;
      if (e.status !== 'FALHOU') return problema(res, 409, 'Só dá para reenviar o que falhou'), true;
      Object.assign(e, { status: 'PENDENTE', tentativas: 0, proximaTentativa: agora() });
      return json(res, e), true;
    }
    if (p === '/api/v1/notificacoes/lembretes' && req.method === 'GET') {
      const empresaId = url.searchParams.get('empresaId');
      return json(res, lembretes.filter((l) => !empresaId || l.empresaId === empresaId)
        .sort((a, b) => (a.status === 'AGENDADO' ? 0 : 1) - (b.status === 'AGENDADO' ? 0 : 1) || a.quando.localeCompare(b.quando))), true;
    }
    if (p === '/api/v1/notificacoes/lembretes' && req.method === 'POST') {
      if (!corpo.texto?.trim()) return problema(res, 400, 'Escreva do que é o lembrete'), true;
      if (!corpo.quando || new Date(corpo.quando).getTime() <= Date.now() + 30_000) return problema(res, 400, 'Escolha uma data e hora no futuro'), true;
      const nome = ator.nome ?? null;
      const l = { id: randomUUID(), empresaId: corpo.empresaId ?? null, texto: corpo.texto.trim(), quando: corpo.quando,
        destino: destino(corpo.canal, corpo.para), status: 'AGENDADO', criadoPorNome: nome, criadoEm: agora(), disparadoEm: null };
      lembretes.push(l);
      return json(res, l, 201), true;
    }
    if ((m = p.match(/^\/api\/v1\/notificacoes\/lembretes\/([^/]+)\/cancelar$/)) && req.method === 'POST') {
      const l = lembretes.find((x) => x.id === m[1]);
      if (!l) return problema(res, 404, 'Lembrete não encontrado'), true;
      if (l.status !== 'AGENDADO') return problema(res, 409, 'Este lembrete já foi enviado ou cancelado'), true;
      l.status = 'CANCELADO';
      return json(res, l), true;
    }
  } catch (erro) {
    return problema(res, 400, erro.message), true;
  }
  return problema(res, 404, `Rota não simulada: ${req.method} ${p}`), true;
}
