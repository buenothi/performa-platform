// Agenda da API simulada: conectar Google/Outlook sem sair do ng serve e eventos de exemplo na semana.
// "Conectar" devolve um endereço de retorno da própria API simulada, que marca a conexão e volta para /agenda,
// como a volta do OAuth faz no sistema real (o provedor de verdade fica de fora).
import { randomUUID } from 'node:crypto';
import { integracaoLigada } from './configuracoes-simuladas.mjs';

const PROVEDORES = [
  { provedor: 'GOOGLE', nome: 'Google Agenda', integracao: 'GOOGLE_AGENDA', caminho: 'google' },
  { provedor: 'MICROSOFT', nome: 'Outlook (Microsoft)', integracao: 'MICROSOFT_AGENDA', caminho: 'microsoft' },
];

/** usuarioId → { GOOGLE: { conta, situacao, conectadaEm }, ... } */
const conexoes = new Map();
/** state → { usuarioId, provedor } */
const pendentes = new Map();

const daPessoa = (ator) => {
  if (!conexoes.has(ator.usuarioId)) conexoes.set(ator.usuarioId, {});
  return conexoes.get(ator.usuarioId);
};

// Compromissos de exemplo, por dia útil da semana (0 = segunda). Horas no fuso de São Paulo.
const MODELOS = [
  [0, 9, 30, 30, 'Alinhamento semanal do time', null, 'GOOGLE', true],
  [0, 14, 0, 60, 'Diagnóstico: Silva & Moraes Advocacia', 'Av. Paulista, 1000 · cj 52', 'GOOGLE', false],
  [1, 10, 0, 45, 'Proposta: Clínica Sorriso Pleno', null, 'MICROSOFT', true],
  [1, 16, 30, 30, 'Follow-up: Gama Saúde (lead do Instagram)', null, 'GOOGLE', false],
  [2, 11, 0, 60, 'Kickoff de onboarding: Alfa Corretora', null, 'MICROSOFT', true],
  [3, 9, 0, 30, 'Ligar para Épsilon Imóveis', null, 'GOOGLE', false],
  [3, 15, 0, 90, 'Implantação n8n: Beta Contábil', 'Remoto', 'MICROSOFT', true],
  [4, 17, 0, 30, 'Revisão do funil da semana', null, 'GOOGLE', true],
];

function eventos(ator, de, ate) {
  const minhas = daPessoa(ator);
  const lista = [];
  // Segunda-feira 00:00 em São Paulo (UTC-3) da semana de "de", e as seguintes até "ate".
  const inicio = new Date(de);
  const dia = (inicio.getUTCDay() + 6) % 7;
  let segunda = Date.UTC(inicio.getUTCFullYear(), inicio.getUTCMonth(), inicio.getUTCDate() - dia, 3);
  for (; segunda < ate.getTime(); segunda += 7 * 86_400_000) {
    for (const [d, h, m, duracao, titulo, local, provedor, reuniao] of MODELOS) {
      const c = minhas[provedor];
      if (!c || c.situacao !== 'ATIVA') continue;
      const ini = new Date(segunda + d * 86_400_000 + (h * 60 + m) * 60_000);
      if (ini < de || ini >= ate) continue;
      lista.push({
        provedor, id: `${provedor}-${ini.getTime()}`, titulo, inicio: ini.toISOString(),
        fim: new Date(ini.getTime() + duracao * 60_000).toISOString(), diaInteiro: false, local,
        linkDaReuniao: reuniao ? (provedor === 'GOOGLE' ? 'https://meet.google.com/abc-defg-hij' : 'https://teams.microsoft.com/l/meetup-join/exemplo') : null,
        link: provedor === 'GOOGLE' ? 'https://calendar.google.com/calendar/r' : 'https://outlook.live.com/calendar/',
      });
    }
    // Um evento de dia inteiro na quarta, para ver como aparece.
    if (minhas.GOOGLE?.situacao === 'ATIVA') {
      const ini = new Date(segunda + 2 * 86_400_000);
      if (ini >= de && ini < ate) {
        lista.push({ provedor: 'GOOGLE', id: `dia-${ini.getTime()}`, titulo: 'Plantão de suporte', inicio: ini.toISOString(),
          fim: new Date(ini.getTime() + 86_400_000).toISOString(), diaInteiro: true, local: null, linkDaReuniao: null,
          link: 'https://calendar.google.com/calendar/r' });
      }
    }
  }
  lista.sort((a, b) => a.inicio.localeCompare(b.inicio) || a.fim.localeCompare(b.fim));
  const avisos = PROVEDORES.filter((p) => minhas[p.provedor]?.situacao === 'RECONECTAR').map((p) => ({
    provedor: p.provedor, conta: minhas[p.provedor].conta, motivo: 'RECONECTAR',
    mensagem: `${p.nome} não aceita mais o acesso que você deu. Conecte de novo.`,
  }));
  return { de: de.toISOString(), ate: ate.toISOString(), eventos: lista, avisos };
}

/** Devolve true se tratou a rota. */
export function rotasDeAgenda({ req, res, ator, url, json, problema }) {
  const p = url.pathname;
  if (!p.startsWith('/api/v1/agenda')) return false;
  let m;
  if (p === '/api/v1/agenda/conexoes' && req.method === 'GET') {
    const minhas = daPessoa(ator);
    return json(res, {
      provedores: PROVEDORES.map((x) => ({
        provedor: x.provedor, nome: x.nome, disponivel: integracaoLigada(x.integracao),
        enderecoDeRetorno: `http://localhost:8081/api/v1/agenda/retorno/${x.caminho}`, conexao: minhas[x.provedor] ?? null,
      })),
    }), true;
  }
  if ((m = p.match(/^\/api\/v1\/agenda\/conexoes\/(google|microsoft)$/))) {
    const x = PROVEDORES.find((y) => y.caminho === m[1]);
    if (req.method === 'POST') {
      if (!integracaoLigada(x.integracao)) {
        return problema(res, 409, `${x.nome} ainda não está configurado. Peça ao administrador para ligar em Configurações > Integrações.`), true;
      }
      const state = randomUUID();
      pendentes.set(state, { usuarioId: ator.usuarioId, provedor: x.provedor });
      return json(res, { url: `/api/v1/agenda/retorno/${x.caminho}?code=simulado&state=${state}` }), true;
    }
    if (req.method === 'DELETE') {
      const minhas = daPessoa(ator);
      if (!minhas[x.provedor]) return problema(res, 404, `Você não está conectado a ${x.nome}.`), true;
      delete minhas[x.provedor];
      return json(res, undefined, 204), true;
    }
  }
  if ((m = p.match(/^\/api\/v1\/agenda\/retorno\/(google|microsoft)$/)) && req.method === 'GET') {
    const x = PROVEDORES.find((y) => y.caminho === m[1]);
    const state = url.searchParams.get('state');
    const pendente = pendentes.get(state);
    pendentes.delete(state);
    let destino = `/agenda?provedor=${x.caminho}&conexao=ok`;
    if (!pendente || pendente.usuarioId !== ator.usuarioId || pendente.provedor !== x.provedor) {
      destino = `/agenda?provedor=${x.caminho}&conexao=erro&motivo=AUTORIZACAO_INVALIDA`;
    } else {
      const usuario = (ator.email ?? 'pessoa@performacloud.com.br').split('@')[0];
      daPessoa(ator)[x.provedor] = { conta: x.provedor === 'GOOGLE' ? `${usuario}@gmail.com` : `${usuario}@outlook.com`,
        situacao: 'ATIVA', conectadaEm: new Date().toISOString() };
    }
    res.writeHead(302, { location: destino });
    res.end();
    return true;
  }
  if (p === '/api/v1/agenda/eventos' && req.method === 'GET') {
    const de = new Date(url.searchParams.get('de'));
    const ate = new Date(url.searchParams.get('ate'));
    if (isNaN(de) || isNaN(ate) || ate <= de) return problema(res, 400, 'Informe um intervalo em que o fim venha depois do início.'), true;
    if (ate - de > 93 * 86_400_000) return problema(res, 400, 'Consulte no máximo 93 dias por vez.'), true;
    return json(res, eventos(ator, de, ate)), true;
  }
  return problema(res, 404, `Rota não simulada: ${req.method} ${p}`), true;
}
