// Financeiro da API simulada (Service Manager > Financeiro): plano de contas, lançamentos em partidas dobradas,
// cobranças dos contratos, despesas e os relatórios. Imita core-api/.../financeiro; os dados ficam em memória.
// O plano de contas sai da própria migração V18 (o mesmo plano que a Core API cria).
import { readFileSync } from 'node:fs';
import { randomUUID } from 'node:crypto';

const V18 = new URL('../../core-api/src/main/resources/db/migration/V18__financeiro.sql', import.meta.url);
const sqlNulo = (v) => (v === 'null' ? null : v.replace(/^'|'$/g, ''));

const contas = [];
for (const m of readFileSync(V18, 'utf8').matchAll(
  /\('([\d.]+)',\s*'((?:[^']|'')*)',\s*'(\w+)',\s*'(\w+)',\s*'(\w+)',\s*(null|'\w+'),\s*(true|false),\s*(null|'\w+'),\s*(null|'\w+')\)/g)) {
  const [, codigo, nome, grupo, tipo, natureza, papel, disp, classe, atividade] = m;
  contas.push({ id: `c-${codigo}`, codigo, nome: nome.replace(/''/g, "'"), grupo, tipo, natureza, papel: sqlNulo(papel),
    disponibilidade: disp === 'true', classeDre: sqlNulo(classe), atividadeFluxo: sqlNulo(atividade), descricao: null,
    ativa: true, versao: 0 });
}
const paiDe = (codigo) => (codigo.includes('.') ? codigo.replace(/\.\d+$/, '') : null);
const porCodigo = (codigo) => contas.find((c) => c.codigo === codigo);
const porId = (id) => contas.find((c) => c.id === id);
const porPapel = (papel) => contas.find((c) => c.papel === papel);
const ordenar = () => contas.sort((a, b) => {
  const x = a.codigo.split('.').map(Number), y = b.codigo.split('.').map(Number);
  for (let i = 0; i < Math.max(x.length, y.length); i++) if ((x[i] ?? -1) !== (y[i] ?? -1)) return (x[i] ?? -1) - (y[i] ?? -1);
  return 0;
});
/** Valor herdado subindo pela linhagem (classe da DRE, atividade do fluxo). */
function herdado(c, campo) {
  for (let x = c; x; x = porCodigo(paiDe(x.codigo) ?? '')) if (x[campo]) return x[campo];
  return null;
}
const analiticasSob = (c) => contas.filter((x) => x.tipo === 'ANALITICA' && (x.codigo === c.codigo || x.codigo.startsWith(c.codigo + '.')));

// ------------------------------------------------------------------ datas e valores

const iso = (d) => d.toISOString().slice(0, 10);
const hoje = () => iso(new Date());
const somarDias = (data, dias) => { const d = new Date(data + 'T12:00:00'); d.setDate(d.getDate() + dias); return iso(d); };
const mes = (deslocamento, dia) => { const d = new Date(); d.setDate(1); d.setMonth(d.getMonth() + deslocamento); d.setDate(dia); return iso(d); };
const inicioDoMes = () => hoje().slice(0, 8) + '01';
const fimDoMes = () => { const d = new Date(); d.setMonth(d.getMonth() + 1, 0); return iso(d); };
const centavos = (v) => Math.round(v * 100) / 100;
const agora = () => new Date().toISOString();
const diasEntre = (de, ate) => Math.round((new Date(ate + 'T12:00:00') - new Date(de + 'T12:00:00')) / 86_400_000);

// ------------------------------------------------------------------ escrituração

const lancamentos = [];
let numero = 0;

function lancar(data, historico, origem, partidas, { origemId = null, documento = null, estornoDe = null, autor = 'sistema' } = {}) {
  const d = centavos(partidas.filter((p) => p.lado === 'D').reduce((s, p) => s + p.valor, 0));
  const c = centavos(partidas.filter((p) => p.lado === 'C').reduce((s, p) => s + p.valor, 0));
  if (!partidas.some((p) => p.lado === 'D') || !partidas.some((p) => p.lado === 'C')) throw new Error('O lançamento precisa de ao menos um débito e um crédito');
  if (d !== c) throw new Error(`Débitos (${d.toFixed(2)}) e créditos (${c.toFixed(2)}) não fecham`);
  if (bloqueadoAte && data <= bloqueadoAte && !['ENCERRAMENTO'].includes(origem)) {
    if (origem === 'MANUAL') throw new Error(`O período está fechado até ${bloqueadoAte.split('-').reverse().join('/')}: lance numa data posterior ou reabra o período`);
    data = somarDias(bloqueadoAte, 1);
  }
  for (const p of partidas) {
    const conta = porId(p.contaId);
    if (!conta) throw new Error('Conta não encontrada');
    if (conta.tipo !== 'ANALITICA') throw new Error(`A conta ${conta.codigo} - ${conta.nome} é sintética e não recebe lançamentos`);
    if (!conta.ativa) throw new Error(`A conta ${conta.codigo} - ${conta.nome} está desativada`);
  }
  const l = { id: randomUUID(), numero: ++numero, data, historico, documento, origem, origemId, estornoDe, estornadoPor: null,
    valor: d, partidas: partidas.map((p) => ({ contaId: p.contaId, lado: p.lado, valor: centavos(p.valor) })),
    criadoEm: agora(), criadoPor: autor };
  lancamentos.push(l);
  return l;
}

function estornar(l, motivo, data, autor) {
  if (l.estornadoPor) throw new Error(`O lançamento nº ${l.numero} já foi estornado`);
  if (l.estornoDe) throw new Error('Um estorno não se estorna: faça um lançamento novo');
  const e = lancar(data ?? hoje(), `Estorno do lançamento nº ${l.numero} - ${motivo}`, 'ESTORNO',
    l.partidas.map((p) => ({ ...p, lado: p.lado === 'D' ? 'C' : 'D' })), { estornoDe: l.id, autor });
  l.estornadoPor = e.id;
  return e;
}

const comNomes = (l) => ({ ...l, partidas: l.partidas.map((p) => {
  const c = porId(p.contaId);
  return { ...p, contaCodigo: c?.codigo ?? null, contaNome: c?.nome ?? null };
}) });

/** Débitos e créditos por conta analítica no período (de/ate inclusivos; nulos = sem limite). */
function movimentos(de, ate) {
  const m = new Map();
  for (const l of lancamentos) {
    if ((de && l.data < de) || (ate && l.data > ate)) continue;
    for (const p of l.partidas) {
      const x = m.get(p.contaId) ?? { d: 0, c: 0 };
      x[p.lado === 'D' ? 'd' : 'c'] += p.valor;
      m.set(p.contaId, x);
    }
  }
  return m;
}
/** Saldo de uma conta (sintética soma as de baixo) na natureza dela. */
function saldo(conta, mov) {
  let d = 0, c = 0;
  for (const a of analiticasSob(conta)) { const x = mov.get(a.id); if (x) { d += x.d; c += x.c; } }
  return centavos(conta.natureza === 'DEVEDORA' ? d - c : c - d);
}
const disponibilidades = () => contas.filter((c) => c.tipo === 'ANALITICA' && c.disponibilidade).map((c) => c.id);

// ------------------------------------------------------------------ cobranças, despesas e configuração

const config = { diaVencimento: 10, antecedenciaDias: 10, forma: 'INDEFINIDA', multaPercentual: 2, jurosMensal: 1,
  faturarDesde: mes(-3, 1).slice(0, 7), envioAutomatico: true, atualizadoEm: null, atualizadoPor: null, versao: 0 };
const cobrancas = [];
const despesas = [];
const notas = [];
let numeroDaNota = 1040;
const nfse = { ativa: true, emitirQuando: 'RECEBIMENTO', emitirDesde: mes(-3, 1), servicoMunicipalId: null,
  servicoMunicipalCodigo: '01.07', servicoMunicipalNome: 'Suporte técnico em informática',
  descricaoServico: '{{descricao}} - competência {{competencia}}', observacoes: null, iss: 2, pis: 0, cofins: 0, csll: 0, ir: 0,
  inss: 0, nbsCodigo: null, situacaoTributaria: null, classificacaoTributaria: null, indicadorOperacao: null,
  provisionarTributos: true, aliquotaProvisao: 6, emissorConfigurado: true, atualizadoEm: null, atualizadoPor: null, versao: 0 };
const exercicios = new Map();
let bloqueadoAte = null;

/** Emite a nota (simulação: a prefeitura autoriza na hora) e provisiona os tributos. */
function emitirNota(c, autor = 'sistema') {
  if (c.status === 'CANCELADA') throw new Error('Cobrança cancelada não tem nota');
  const viva = notaViva(c);
  if (viva && viva.status !== 'ERRO') throw new Error('Esta cobrança já tem nota. Para emitir outra, cancele a atual');
  if (viva) viva.status = 'CANCELADA';
  const numero = String(++numeroDaNota);
  const data = c.recebidaEm ?? hoje();
  const n = { id: randomUUID(), cobrancaId: c.id, empresaId: c.empresaId, empresaNome: c.empresaNome, status: 'AUTORIZADA',
    valor: c.valor, descricao: `${c.descricao} - competência ${c.competencia.slice(5, 7)}/${c.competencia.slice(0, 4)}`,
    competencia: c.competencia + '-01', gateway: 'ASAAS', idExterno: 'inv_' + numero, numero, codigoVerificacao: 'SIM-' + numero,
    pdfUrl: 'https://nfe.prefeitura.sp.gov.br/simulacao/' + numero + '.pdf', xmlUrl: null, emitidaEm: data, erro: null,
    motivoCancelamento: null, lancamentoTributosId: null, criadoEm: agora(), criadoPor: autor, atualizadoEm: agora() };
  if (nfse.provisionarTributos) {
    const v = centavos(c.valor * nfse.aliquotaProvisao / 100);
    n.lancamentoTributosId = lancar(data, `Tributos da NFS-e nº ${numero} - ${n.descricao}`, 'FATURAMENTO', [
      { contaId: porPapel('TRIBUTOS_SOBRE_RECEITA')?.id ?? porCodigo('3.2.1.01').id, lado: 'D', valor: v },
      { contaId: porPapel('TRIBUTOS_A_RECOLHER')?.id ?? porCodigo('2.1.3.01').id, lado: 'C', valor: v },
    ], { origemId: n.id, documento: numero }).id;
  }
  notas.push(n);
  return n;
}

/** Faturas de uma empresa, como o Smart Cloud vê. */
export function faturasDaEmpresa(empresaId, empresas) {
  semear(empresas);
  return cobrancas.filter((c) => c.empresaId === empresaId && c.status !== 'CANCELADA')
    .sort((a, b) => b.vencimento.localeCompare(a.vencimento))
    .map((c) => {
      const j = cobrancaJson(c);
      const n = notaViva(c);
      const aberta = ['PENDENTE', 'VENCIDA', 'PERDIDA'].includes(c.status);
      return { id: c.id, descricao: c.descricao, competencia: c.competencia + '-01', vencimento: c.vencimento, valor: c.valor,
        saldo: aberta ? j.saldo : 0, status: c.status === 'PERDIDA' ? 'VENCIDA' : c.status,
        diasDeAtraso: aberta ? Math.max(0, diasEntre(c.vencimento, hoje())) : 0,
        linkPagamento: ['PENDENTE', 'VENCIDA'].includes(c.status) ? 'https://sandbox.asaas.com/i/simulacao' : null,
        pagaEm: c.status === 'RECEBIDA' ? c.recebidaEm : null,
        nota: n && n.status === 'AUTORIZADA' ? { numero: n.numero, emitidaEm: n.emitidaEm, codigoVerificacao: n.codigoVerificacao,
          pdfUrl: n.pdfUrl, xmlUrl: n.xmlUrl } : null };
    });
}

function fechamento() {
  const atual = Number(hoje().slice(0, 4));
  const primeiro = Math.min(atual, ...lancamentos.map((l) => Number(l.data.slice(0, 4))));
  const lista = [];
  let anterioresEncerrados = true;
  const ultimo = Math.max(0, ...[...exercicios.values()].filter((e) => e.situacao === 'ENCERRADO').map((e) => e.ano));
  for (let ano = primeiro; ano <= atual; ano++) {
    const e = exercicios.get(ano);
    const encerrado = e?.situacao === 'ENCERRADO';
    const motivo = encerrado ? null : ano >= atual ? `O exercício só pode ser encerrado depois de 31/12/${ano}` : !anterioresEncerrados ? 'Encerre antes os exercícios anteriores' : null;
    lista.push({ ano, situacao: e?.situacao ?? 'ABERTO', resultado: encerrado ? e.resultado : dre(`${ano}-01-01`, `${ano}-12-31`).resultadoLiquido,
      registro: e ?? null, podeEncerrar: !encerrado && !motivo, podeReabrir: encerrado && ano === ultimo, motivoSemEncerrar: motivo });
    anterioresEncerrados = anterioresEncerrados && encerrado;
  }
  return { bloqueadoAte, exercicios: lista.reverse() };
}
let semeado = false;
let empresasRef = [];

const RECEITA_DO_TIPO = { MENSALIDADE: 'RECEITA_MENSALIDADE', IMPLANTACAO: 'RECEITA_IMPLANTACAO', AVULSA: 'RECEITA_AVULSA' };

function emitir({ empresaId, contratoId = null, contratoNumero = null, tipo, competencia, descricao, valor, vencimento, forma, contaReceitaId }) {
  const empresa = empresasRef.find((e) => e.id === empresaId);
  const c = { id: randomUUID(), empresaId, empresaNome: empresa?.nomeFantasia ?? empresa?.razaoSocial ?? null, contratoId, contratoNumero,
    tipo, competencia, descricao, valor: centavos(valor), vencimento, status: 'PENDENTE', forma: forma ?? config.forma,
    gateway: 'MANUAL', idExterno: null, linkPagamento: null, enviadaEm: null, erroEnvio: null, recebidaEm: null,
    valorRecebido: null, tarifa: null, motivoCancelamento: null, lancamentoBaixaId: null, valorBaixado: 0, criadoEm: agora(), versao: 0 };
  const l = lancar(competencia + '-01' > vencimento ? vencimento : competencia + '-01', `${descricao} - ${c.empresaNome}`, 'FATURAMENTO', [
    { contaId: porPapel('CLIENTES').id, lado: 'D', valor: c.valor },
    { contaId: contaReceitaId ?? porPapel(RECEITA_DO_TIPO[tipo]).id, lado: 'C', valor: c.valor },
  ], { origemId: c.id });
  c.lancamentoEmissaoId = l.id;
  cobrancas.push(c);
  return c;
}

function receber(c, { data, valorRecebido, tarifa, contaId }, autor = 'sistema') {
  if (c.status === 'RECEBIDA') throw new Error('Esta cobrança já foi recebida');
  if (c.status === 'CANCELADA') throw new Error('Esta cobrança foi cancelada');
  const saldo = centavos(c.valor - (c.valorBaixado ?? 0));
  const recebido = centavos(valorRecebido ?? saldo);
  const t = centavos(tarifa ?? 0);
  const banco = contaId ?? porPapel(c.gateway === 'ASAAS' ? 'BANCO_COBRANCA' : 'BANCO_PADRAO').id;
  const partidas = [
    { contaId: banco, lado: 'D', valor: centavos(recebido - t) },
    { contaId: porPapel('CLIENTES').id, lado: 'C', valor: saldo },
  ];
  if (t > 0) partidas.push({ contaId: porPapel('TARIFAS').id, lado: 'D', valor: t });
  const dif = centavos(recebido - saldo);
  if (dif > 0) partidas.push({ contaId: porPapel('JUROS_RECEBIDOS').id, lado: 'C', valor: dif });
  if (dif < 0) partidas.push({ contaId: porPapel('DESCONTOS').id, lado: 'D', valor: -dif });
  const l = lancar(data, `Recebimento: ${c.descricao} - ${c.empresaNome}`, 'RECEBIMENTO', partidas.filter((p) => p.valor > 0),
    { origemId: c.id, autor });
  Object.assign(c, { status: 'RECEBIDA', recebidaEm: data, valorRecebido: recebido, tarifa: t || null, lancamentoBaixaId: l.id,
    versao: c.versao + 1 });
  return c;
}

function registrarDespesa(corpo, autor = 'sistema') {
  const conta = porId(corpo.contaId);
  if (!conta) throw new Error('Conta não encontrada');
  const d = { id: randomUUID(), descricao: corpo.descricao, fornecedor: corpo.fornecedor ?? null, documento: corpo.documento ?? null,
    contaId: conta.id, competencia: corpo.competencia || corpo.vencimento, vencimento: corpo.vencimento,
    valor: centavos(Number(corpo.valor)), status: 'PENDENTE', pagaEm: null, contaPagamentoId: null,
    observacoes: corpo.observacoes ?? null, criadoEm: agora(), versao: 0 };
  const l = lancar(d.competencia, `${d.descricao}${d.fornecedor ? ' - ' + d.fornecedor : ''}`, 'DESPESA', [
    { contaId: conta.id, lado: 'D', valor: d.valor },
    { contaId: porPapel('FORNECEDORES').id, lado: 'C', valor: d.valor },
  ], { origemId: d.id, documento: d.documento, autor });
  d.lancamentoId = l.id;
  despesas.push(d);
  if (corpo.pagaEm) pagar(d, corpo.pagaEm, corpo.contaPagamentoId, autor);
  return d;
}

function pagar(d, data, contaId, autor = 'sistema') {
  if (d.status !== 'PENDENTE') throw new Error('Só uma despesa a pagar pode ser paga');
  const banco = contaId ?? porPapel('BANCO_PADRAO').id;
  const l = lancar(data, `Pagamento: ${d.descricao}${d.fornecedor ? ' - ' + d.fornecedor : ''}`, 'PAGAMENTO', [
    { contaId: porPapel('FORNECEDORES').id, lado: 'D', valor: d.valor },
    { contaId: banco, lado: 'C', valor: d.valor },
  ], { origemId: d.id, documento: d.documento, autor });
  Object.assign(d, { status: 'PAGA', pagaEm: data, contaPagamentoId: banco, lancamentoPagamentoId: l.id, versao: d.versao + 1 });
  return d;
}

function conferirVencimentos() {
  let n = 0;
  for (const c of cobrancas) if (c.status === 'PENDENTE' && c.vencimento < hoje()) { c.status = 'VENCIDA'; n++; }
  return n;
}

/** Contratos em vigor da simulação: as duas empresas ativas e a suspensa (que ficou devendo). */
const CONTRATOS = [
  { contratoId: 'ct-e4', empresaId: 'e4', numero: '2026/0003', mensal: 1290, inicio: -3 },
  { contratoId: 'ct-e7', empresaId: 'e7', numero: '2026/0005', mensal: 2490, inicio: -2, implantacao: 3500 },
  { contratoId: 'ct-e6', empresaId: 'e6', numero: '2026/0004', mensal: 390, inicio: -3 },
];

function faturar() {
  let geradas = 0;
  const limite = somarDias(hoje(), config.antecedenciaDias);
  for (const k of CONTRATOS) {
    if (!empresasRef.some((e) => e.id === k.empresaId && ['ATIVO', 'SUSPENSO'].includes(e.estagio))) continue;
    for (let i = k.inicio; i <= 1; i++) {
      const competencia = mes(i, 1).slice(0, 7);
      if (competencia < config.faturarDesde) continue;
      const vencimento = mes(i, config.diaVencimento);
      if (vencimento > limite) continue;
      const ja = (tipo) => cobrancas.some((c) => c.contratoId === k.contratoId && c.tipo === tipo && c.competencia === competencia);
      if (!ja('MENSALIDADE')) {
        emitir({ empresaId: k.empresaId, contratoId: k.contratoId, contratoNumero: k.numero, tipo: 'MENSALIDADE', competencia,
          descricao: `Mensalidade ${competencia.slice(5)}/${competencia.slice(0, 4)} - contrato ${k.numero}`, valor: k.mensal,
          vencimento: vencimento < hoje() && i >= 0 ? somarDias(hoje(), 3) : vencimento });
        geradas++;
      }
      if (k.implantacao && i === k.inicio && !ja('IMPLANTACAO')) {
        emitir({ empresaId: k.empresaId, contratoId: k.contratoId, contratoNumero: k.numero, tipo: 'IMPLANTACAO', competencia,
          descricao: `Implantação - contrato ${k.numero}`, valor: k.implantacao, vencimento });
        geradas++;
      }
    }
  }
  return geradas;
}

function semear(empresas) {
  empresasRef = empresas;
  if (semeado) return;
  semeado = true;
  const banco = porPapel('BANCO_PADRAO').id;
  lancar(mes(-3, 2), 'Integralização de capital social', 'MANUAL', [
    { contaId: banco, lado: 'D', valor: 40000 }, { contaId: porCodigo('2.3.1.01').id, lado: 'C', valor: 40000 },
  ], { documento: 'Contrato social', autor: 'Thiago Bueno' });
  faturar();
  // As cobranças passadas foram pagas (algumas com atraso e juros), menos as da Maria Aparecida (suspensa).
  for (const c of cobrancas.filter((x) => x.vencimento < hoje() && x.empresaId !== 'e6')) {
    const atraso = c.empresaId === 'e7' && c.tipo === 'MENSALIDADE' ? 4 : 0;
    receber(c, { data: somarDias(c.vencimento, atraso), valorRecebido: atraso ? centavos(c.valor * 1.0213) : c.valor, tarifa: 1.99 });
  }
  const conta = (codigo) => porCodigo(codigo).id;
  for (const i of [-3, -2, -1, 0]) {
    const pago = i < 0;
    registrarDespesa({ descricao: 'Servidores e banco de dados', fornecedor: 'AWS', contaId: conta('4.1.1.01'), vencimento: mes(i, 5),
      valor: 812.4, pagaEm: pago ? mes(i, 5) : null });
    registrarDespesa({ descricao: 'Honorários contábeis', fornecedor: 'Contábil Exata', contaId: conta('4.2.1.05'), vencimento: mes(i, 15),
      valor: 650, pagaEm: pago || mes(i, 15) < hoje() ? mes(i, 15) : null });
    registrarDespesa({ descricao: 'Pró-labore', fornecedor: null, contaId: conta('4.2.1.02'), vencimento: mes(i, 28), valor: 3000,
      pagaEm: pago ? mes(i, 28) : null });
  }
  registrarDespesa({ descricao: 'Anúncios LinkedIn - campanha advocacia', fornecedor: 'LinkedIn', contaId: conta('4.2.2.01'),
    vencimento: mes(-1, 20), valor: 1200, pagaEm: mes(-1, 20) });
  registrarDespesa({ descricao: 'Notebook para o time técnico', fornecedor: 'Dell', documento: 'NF 88123', contaId: conta('1.2.3.02'),
    vencimento: mes(-2, 12), valor: 6800, pagaEm: mes(-2, 12) });
  registrarDespesa({ descricao: 'Licenças Microsoft 365', fornecedor: 'Microsoft', contaId: conta('4.1.1.02'), vencimento: somarDias(hoje(), -2),
    valor: 459.9 });
  conferirVencimentos();
  for (const c of cobrancas.filter((x) => x.status === 'RECEBIDA' && x.competencia + '-01' >= nfse.emitirDesde)) emitirNota(c);
  const comErro = cobrancas.find((x) => x.status === 'RECEBIDA' && notaViva(x));
  if (comErro) Object.assign(notaViva(comErro), { status: 'ERRO', numero: null, pdfUrl: null, emitidaEm: null,
    erro: 'Inscrição municipal do tomador não encontrada na prefeitura (simulação)' });
}

// ------------------------------------------------------------------ relatórios

function razao(ids, natureza, de, ate) {
  const conjunto = new Set(ids);
  const antes = movimentos(null, somarDias(de, -1));
  let d0 = 0, c0 = 0;
  for (const id of ids) { const x = antes.get(id); if (x) { d0 += x.d; c0 += x.c; } }
  const sinal = natureza === 'DEVEDORA' ? 1 : -1;
  let corrente = centavos(sinal * (d0 - c0));
  const saldoInicial = corrente;
  const linhas = [];
  for (const l of [...lancamentos].sort((a, b) => a.data.localeCompare(b.data) || a.numero - b.numero)) {
    if (l.data < de || l.data > ate) continue;
    const nossas = l.partidas.filter((p) => conjunto.has(p.contaId));
    if (!nossas.length) continue;
    const deb = nossas.filter((p) => p.lado === 'D').reduce((s, p) => s + p.valor, 0);
    const cre = nossas.filter((p) => p.lado === 'C').reduce((s, p) => s + p.valor, 0);
    if (centavos(deb - cre) === 0 && conjunto.size > 1) continue; // transferência entre caixa e bancos
    const entrada = natureza === 'DEVEDORA' ? deb : cre;
    const saida = natureza === 'DEVEDORA' ? cre : deb;
    corrente = centavos(corrente + entrada - saida);
    const outras = l.partidas.filter((p) => !conjunto.has(p.contaId)).map((p) => porId(p.contaId)?.nome);
    linhas.push({ lancamentoId: l.id, numero: l.numero, data: l.data, historico: l.historico, documento: l.documento, origem: l.origem,
      contrapartida: [...new Set(outras)].join(', ') || '(entre contas do próprio relatório)', entrada: centavos(entrada),
      saida: centavos(saida), saldo: corrente });
  }
  const totalEntradas = centavos(linhas.reduce((s, x) => s + x.entrada, 0));
  const totalSaidas = centavos(linhas.reduce((s, x) => s + x.saida, 0));
  return { de, ate, natureza, saldoInicial, linhas, totalEntradas, totalSaidas, saldoFinal: corrente };
}

function balancete(de, ate, comZeradas) {
  const antes = movimentos(null, somarDias(de, -1));
  const periodo = movimentos(de, ate);
  const linhas = [];
  for (const c of contas) {
    let d = 0, cr = 0;
    for (const a of analiticasSob(c)) { const x = periodo.get(a.id); if (x) { d += x.d; cr += x.c; } }
    const anterior = saldo(c, antes);
    const atual = centavos(anterior + (c.natureza === 'DEVEDORA' ? d - cr : cr - d));
    if (!comZeradas && !anterior && !d && !cr) continue;
    linhas.push({ contaId: c.id, codigo: c.codigo, nome: c.nome, nivel: c.codigo.split('.').length, tipo: c.tipo, grupo: c.grupo,
      natureza: c.natureza, saldoAnterior: anterior, debitos: centavos(d), creditos: centavos(cr), saldoAtual: atual });
  }
  const analiticas = linhas.filter((l) => l.tipo === 'ANALITICA');
  const totalDebitos = centavos(analiticas.reduce((s, l) => s + l.debitos, 0));
  const totalCreditos = centavos(analiticas.reduce((s, l) => s + l.creditos, 0));
  const devedor = (l) => (l.natureza === 'DEVEDORA' ? l.saldoAtual : -l.saldoAtual);
  const saldosDevedores = centavos(analiticas.filter((l) => devedor(l) > 0).reduce((s, l) => s + devedor(l), 0));
  const saldosCredores = centavos(analiticas.filter((l) => devedor(l) < 0).reduce((s, l) => s - devedor(l), 0));
  return { de, ate, linhas, totalDebitos, totalCreditos, saldosDevedores, saldosCredores,
    fechado: totalDebitos === totalCreditos && saldosDevedores === saldosCredores };
}

function balanco(ate) {
  const mov = movimentos(null, ate);
  const linhas = (grupo) => contas.filter((c) => c.grupo === grupo).map((c) => ({ contaId: c.id, codigo: c.codigo, nome: c.nome,
    nivel: c.codigo.split('.').length, tipo: c.tipo, valor: saldo(c, mov) })).filter((l) => l.valor !== 0);
  const receitas = saldo(porCodigo('3'), mov);
  const custos = saldo(porCodigo('4'), mov);
  const resultadoDoPeriodo = centavos(receitas - custos);
  const totalAtivo = saldo(porCodigo('1'), mov);
  const totalPassivo = centavos(contas.filter((c) => c.grupo === 'PASSIVO' && c.tipo === 'ANALITICA').reduce((s, c) => s + saldo(c, mov), 0));
  const totalPatrimonioLiquido = centavos(contas.filter((c) => c.grupo === 'PATRIMONIO_LIQUIDO' && c.tipo === 'ANALITICA')
    .reduce((s, c) => s + saldo(c, mov), 0) + resultadoDoPeriodo);
  const totalPassivoEPatrimonio = centavos(totalPassivo + totalPatrimonioLiquido);
  return { ate, ativo: linhas('ATIVO'), passivo: linhas('PASSIVO'), patrimonioLiquido: linhas('PATRIMONIO_LIQUIDO'), resultadoDoPeriodo,
    totalAtivo, totalPassivo, totalPatrimonioLiquido, totalPassivoEPatrimonio, fechado: totalAtivo === totalPassivoEPatrimonio };
}

const CLASSES = { RECEITA_BRUTA: 'Receita operacional bruta', DEDUCAO: 'Deduções da receita bruta', CUSTO: 'Custos dos serviços prestados',
  DESPESA_OPERACIONAL: 'Despesas operacionais', OUTRAS_RECEITAS: 'Outras receitas', OUTRAS_DESPESAS: 'Outras despesas',
  RECEITA_FINANCEIRA: 'Receitas financeiras', DESPESA_FINANCEIRA: 'Despesas financeiras', TRIBUTOS_SOBRE_LUCRO: 'IRPJ e CSLL' };

function dre(de, ate) {
  const mov = movimentos(de, ate);
  const secoes = Object.entries(CLASSES).map(([classe, rotulo]) => ({ classe, rotulo, total: 0, contas: [] }));
  for (const c of contas) {
    if (!['RECEITA', 'DESPESA'].includes(c.grupo) || c.tipo !== 'ANALITICA') continue;
    const x = mov.get(c.id);
    if (!x || (!x.d && !x.c)) continue;
    const s = secoes.find((s) => s.classe === herdado(c, 'classeDre'));
    const valor = centavos(x.c - x.d);
    s.contas.push({ contaId: c.id, codigo: c.codigo, nome: c.nome, valor });
    s.total = centavos(s.total + valor);
  }
  const t = Object.fromEntries(secoes.map((s) => [s.classe, s.total]));
  const receitaLiquida = centavos(t.RECEITA_BRUTA + t.DEDUCAO);
  const lucroBruto = centavos(receitaLiquida + t.CUSTO);
  const resultadoOperacional = centavos(lucroBruto + t.DESPESA_OPERACIONAL + t.OUTRAS_RECEITAS + t.OUTRAS_DESPESAS);
  const resultadoAntesDosTributos = centavos(resultadoOperacional + t.RECEITA_FINANCEIRA + t.DESPESA_FINANCEIRA);
  return { de, ate, secoes, receitaLiquida, lucroBruto, resultadoOperacional, resultadoAntesDosTributos,
    resultadoLiquido: centavos(resultadoAntesDosTributos + t.TRIBUTOS_SOBRE_LUCRO) };
}

const ATIVIDADES = { OPERACIONAL: 'Atividades operacionais', INVESTIMENTO: 'Atividades de investimento', FINANCIAMENTO: 'Atividades de financiamento' };

function fluxoDeCaixa(de, ate) {
  const caixa = new Set(disponibilidades());
  const antes = movimentos(null, somarDias(de, -1));
  const saldoInicial = centavos([...caixa].reduce((s, id) => { const x = antes.get(id); return s + (x ? x.d - x.c : 0); }, 0));
  const atividades = Object.entries(ATIVIDADES).map(([atividade, rotulo]) => ({ atividade, rotulo, entradas: new Map(), saidas: new Map() }));
  const porMes = new Map();
  for (let m = de.slice(0, 7); m <= ate.slice(0, 7); m = somarDias(m + '-28', 5).slice(0, 7)) porMes.set(m, { entradas: 0, saidas: 0 });
  for (const l of lancamentos) {
    if (l.data < de || l.data > ate) continue;
    const liquido = l.partidas.filter((p) => caixa.has(p.contaId)).reduce((s, p) => s + (p.lado === 'D' ? p.valor : -p.valor), 0);
    if (!centavos(liquido)) continue;
    // Crédito na contrapartida = dinheiro entrando; débito = saindo (como no FluxoDeCaixa da Core API).
    for (const p of l.partidas.filter((x) => !caixa.has(x.contaId))) {
      const conta = porId(p.contaId);
      const a = atividades.find((x) => x.atividade === (herdado(conta, 'atividadeFluxo') ?? 'OPERACIONAL'));
      const alvo = p.lado === 'C' ? a.entradas : a.saidas;
      alvo.set(conta.id, (alvo.get(conta.id) ?? 0) + p.valor);
    }
    const m = porMes.get(l.data.slice(0, 7));
    if (liquido > 0) m.entradas += liquido; else m.saidas -= liquido;
  }
  const itens = (mapa) => [...mapa].map(([id, valor]) => { const c = porId(id); return { contaId: id, codigo: c.codigo, nome: c.nome, valor: centavos(valor) }; })
    .filter((i) => i.valor).sort((a, b) => a.codigo.localeCompare(b.codigo));
  const prontas = atividades.map((a) => {
    const entradas = itens(a.entradas), saidas = itens(a.saidas);
    const totalEntradas = centavos(entradas.reduce((s, i) => s + i.valor, 0));
    const totalSaidas = centavos(saidas.reduce((s, i) => s + i.valor, 0));
    return { atividade: a.atividade, rotulo: a.rotulo, entradas, saidas, totalEntradas, totalSaidas, liquido: centavos(totalEntradas - totalSaidas) };
  });
  const variacao = centavos(prontas.reduce((s, a) => s + a.liquido, 0));
  let corrente = saldoInicial;
  const meses = [...porMes].sort(([a], [b]) => a.localeCompare(b)).map(([mes, m]) => {
    corrente = centavos(corrente + m.entradas - m.saidas);
    return { mes, entradas: centavos(m.entradas), saidas: centavos(m.saidas), saldoFinal: corrente };
  });
  return { de, ate, saldoInicial, atividades: prontas, variacao, saldoFinal: centavos(saldoInicial + variacao), meses };
}

function resumo() {
  const mov = movimentos(null, hoje());
  const saldoDisponivel = centavos(disponibilidades().reduce((s, id) => { const x = mov.get(id); return s + (x ? x.d - x.c : 0); }, 0));
  const abertas = cobrancas.filter((c) => ['PENDENTE', 'VENCIDA'].includes(c.status));
  const vencidas = abertas.filter((c) => c.vencimento < hoje());
  const pendentes = despesas.filter((d) => d.status === 'PENDENTE');
  const d = dre(inicioDoMes(), fimDoMes());
  const receitaDoMes = centavos(d.secoes.filter((s) => ['RECEITA_BRUTA', 'DEDUCAO', 'RECEITA_FINANCEIRA', 'OUTRAS_RECEITAS'].includes(s.classe))
    .reduce((s, x) => s + x.total, 0));
  const despesasDoMes = centavos(-d.secoes.filter((s) => ['CUSTO', 'DESPESA_OPERACIONAL', 'DESPESA_FINANCEIRA', 'OUTRAS_DESPESAS', 'TRIBUTOS_SOBRE_LUCRO']
    .includes(s.classe)).reduce((s, x) => s + x.total, 0));
  const f = fluxoDeCaixa(inicioDoMes(), hoje());
  const soma = (l) => centavos(l.reduce((s, c) => s + c.valor, 0));
  return { saldoDisponivel, aReceber: soma(abertas), vencido: soma(vencidas), clientesInadimplentes: new Set(vencidas.map((c) => c.empresaId)).size,
    aPagar: soma(pendentes), aPagarVencido: soma(pendentes.filter((x) => x.vencimento < hoje())), receitaDoMes, despesasDoMes,
    resultadoDoMes: centavos(receitaDoMes - despesasDoMes), recebidoNoMes: centavos(f.atividades.reduce((s, a) => s + a.totalEntradas, 0)),
    pagoNoMes: centavos(f.atividades.reduce((s, a) => s + a.totalSaidas, 0)) };
}

function adimplencia() {
  const ids = [...new Set(cobrancas.map((c) => c.empresaId))];
  const umAno = somarDias(hoje(), -365);
  return ids.map((id) => {
    const doCliente = cobrancas.filter((c) => c.empresaId === id);
    const abertas = doCliente.filter((c) => ['PENDENTE', 'VENCIDA'].includes(c.status));
    const vencidas = abertas.filter((c) => c.vencimento < hoje());
    const recebidas = doCliente.filter((c) => c.status === 'RECEBIDA');
    return { empresaId: id, razaoSocial: empresasRef.find((e) => e.id === id)?.razaoSocial ?? null, inadimplente: vencidas.length > 0,
      emAberto: centavos(abertas.reduce((s, c) => s + c.valor, 0)), vencido: centavos(vencidas.reduce((s, c) => s + c.valor, 0)),
      cobrancasVencidas: vencidas.length, maiorAtrasoDias: Math.max(0, ...vencidas.map((c) => diasEntre(c.vencimento, hoje()))),
      proximoVencimento: abertas.filter((c) => c.vencimento >= hoje()).map((c) => c.vencimento).sort()[0] ?? null,
      recebido12Meses: centavos(recebidas.filter((c) => c.recebidaEm >= umAno).reduce((s, c) => s + c.valorRecebido, 0)),
      ultimoRecebimento: recebidas.map((c) => c.recebidaEm).sort().at(-1) ?? null };
  }).sort((a, b) => Number(b.inadimplente) - Number(a.inadimplente) || b.vencido - a.vencido);
}

// ------------------------------------------------------------------ respostas

function contaJson(c, mov) {
  return { ...c, contaPaiId: porCodigo(paiDe(c.codigo) ?? '')?.id ?? null, nivel: c.codigo.split('.').length,
    classeDreEfetiva: ['RECEITA', 'DESPESA'].includes(c.grupo) ? herdado(c, 'classeDre') : null,
    atividadeFluxoEfetiva: herdado(c, 'atividadeFluxo') ?? 'OPERACIONAL', saldo: mov ? saldo(c, mov) : null };
}
const notaViva = (c) => notas.find((n) => n.cobrancaId === c.id && n.status !== 'CANCELADA') ?? null;
const notaResumo = (n) => (n ? { id: n.id, status: n.status, numero: n.numero, emitidaEm: n.emitidaEm, pdfUrl: n.pdfUrl, erro: n.erro } : null);
const cobrancaJson = (c) => ({ ...c, saldo: centavos(c.valor - (c.valorBaixado ?? 0)), nota: notaResumo(notaViva(c)),
  diasDeAtraso: ['PENDENTE', 'VENCIDA'].includes(c.status) ? Math.max(0, diasEntre(c.vencimento, hoje())) : 0 });
const despesaJson = (d) => { const c = porId(d.contaId); return { ...d, contaCodigo: c?.codigo ?? null, contaNome: c?.nome ?? null,
  atrasada: d.status === 'PENDENTE' && d.vencimento < hoje() }; };
const configJson = () => ({ ...config, bancoConfigurado: false });

/** Rotas /api/v1/financeiro/*. Devolve true quando atendeu. */
export function rotasDoFinanceiro({ req, res, corpo, ator, url, json, problema, empresas }) {
  const p = url.pathname;
  if (!p.startsWith('/api/v1/financeiro/')) return false;
  semear(empresas);
  const q = (k) => url.searchParams.get(k);
  const r = p.slice('/api/v1/financeiro'.length);
  const metodo = req.method;
  const autor = ator.nome ?? 'Você';
  const versaoPedida = Number((req.headers['if-match'] ?? '').replace(/\D/g, ''));
  const periodo = () => [q('de') || inicioDoMes(), q('ate') || fimDoMes()];
  let m;
  try {
    if (r === '/resumo') return json(res, resumo()), true;

    // plano de contas
    if (r === '/contas' && metodo === 'GET') {
      const mov = q('saldos') === 'true' ? movimentos(null, q('ate') || hoje()) : null;
      return json(res, ordenar().map((c) => contaJson(c, mov))), true;
    }
    if (r === '/contas' && metodo === 'POST') {
      const pai = porId(corpo.contaPaiId);
      if (!pai) return problema(res, 404, 'Conta-mãe não encontrada'), true;
      const codigo = (corpo.codigo ?? '').trim();
      if (!codigo.startsWith(pai.codigo + '.') || !/^\d+$/.test(codigo.slice(pai.codigo.length + 1))) {
        return problema(res, 400, `O código de uma conta sob ${pai.codigo} deve ser ${pai.codigo}.<número>`), true;
      }
      if (pai.tipo !== 'SINTETICA') return problema(res, 422, `A conta ${pai.codigo} é analítica e não pode ter subcontas`), true;
      if (porCodigo(codigo)) return problema(res, 409, `Já existe a conta ${codigo}`), true;
      if (!corpo.nome?.trim()) return problema(res, 400, 'Dê um nome à conta'), true;
      const c = { id: randomUUID(), codigo, nome: corpo.nome.trim(), grupo: pai.grupo, tipo: corpo.tipo ?? 'ANALITICA',
        natureza: corpo.natureza ?? pai.natureza, papel: null, disponibilidade: pai.grupo === 'ATIVO' && !!corpo.disponibilidade,
        classeDre: corpo.classeDre ?? null, atividadeFluxo: corpo.atividadeFluxo ?? null, descricao: corpo.descricao ?? null, ativa: true, versao: 0 };
      contas.push(c);
      return json(res, contaJson(c), 201), true;
    }
    if ((m = r.match(/^\/contas\/papeis\/(\w+)$/)) && metodo === 'PUT') {
      const nova = porId(corpo.contaId);
      if (!nova) return problema(res, 404, 'Conta não encontrada'), true;
      if (nova.tipo !== 'ANALITICA') return problema(res, 422, 'Só uma conta analítica pode ser usada pela automação'), true;
      const antiga = porPapel(m[1]);
      if (antiga && antiga.grupo !== nova.grupo) return problema(res, 422, `A conta precisa ser do grupo ${antiga.grupo}`), true;
      if (nova.papel && nova.papel !== m[1]) return problema(res, 422, `A conta ${nova.codigo} já é usada como ${nova.papel}`), true;
      if (antiga) antiga.papel = null;
      nova.papel = m[1];
      return json(res, contaJson(nova)), true;
    }
    if ((m = r.match(/^\/contas\/([^/]+)$/))) {
      const c = porId(m[1]);
      if (!c) return problema(res, 404, 'Conta não encontrada'), true;
      if (metodo === 'PUT') {
        if (versaoPedida !== c.versao) return problema(res, 412, 'Outra pessoa alterou esta conta. Recarregue e tente de novo.'), true;
        if (corpo.ativa === false && c.papel) return problema(res, 422, `A conta ${c.codigo} é usada pela automação (${c.papel}); troque antes de desativar`), true;
        if (corpo.ativa === false && analiticasSob(c).length && contas.some((x) => x !== c && x.ativa && x.codigo.startsWith(c.codigo + '.'))) {
          return problema(res, 422, `A conta ${c.codigo} tem subcontas ativas`), true;
        }
        Object.assign(c, { nome: corpo.nome.trim(), disponibilidade: c.grupo === 'ATIVO' && !!corpo.disponibilidade, classeDre: corpo.classeDre ?? null,
          atividadeFluxo: corpo.atividadeFluxo ?? null, descricao: corpo.descricao ?? null, ativa: corpo.ativa ?? c.ativa, versao: c.versao + 1 });
        return json(res, contaJson(c)), true;
      }
      if (metodo === 'DELETE') {
        if (c.papel) return problema(res, 422, `A conta ${c.codigo} é usada pela automação`), true;
        if (contas.some((x) => paiDe(x.codigo) === c.codigo)) return problema(res, 422, `A conta ${c.codigo} tem subcontas`), true;
        if (lancamentos.some((l) => l.partidas.some((x) => x.contaId === c.id))) {
          return problema(res, 422, `A conta ${c.codigo} já tem lançamentos: desative em vez de excluir`), true;
        }
        if (c.codigo.split('.').length === 1) return problema(res, 422, 'Os grupos do plano não se excluem'), true;
        contas.splice(contas.indexOf(c), 1);
        return res.writeHead(204).end(), true;
      }
    }

    // lançamentos
    if (r === '/lancamentos' && metodo === 'GET') {
      const busca = (q('busca') ?? '').toLowerCase();
      const [de, ate] = [q('de'), q('ate')];
      return json(res, lancamentos.filter((l) => (!de || l.data >= de) && (!ate || l.data <= ate) && (!q('origem') || l.origem === q('origem')) &&
        (!q('contaId') || l.partidas.some((x) => x.contaId === q('contaId'))) &&
        (!busca || l.historico.toLowerCase().includes(busca) || (l.documento ?? '').toLowerCase().includes(busca) || String(l.numero) === busca))
        .sort((a, b) => b.data.localeCompare(a.data) || b.numero - a.numero).slice(0, 500).map(comNomes)), true;
    }
    if (r === '/lancamentos' && metodo === 'POST') {
      return json(res, comNomes(lancar(corpo.data, corpo.historico, 'MANUAL', corpo.partidas.map((x) => ({ ...x, valor: Number(x.valor) })),
        { documento: corpo.documento, autor })), 201), true;
    }
    if ((m = r.match(/^\/lancamentos\/([^/]+)(\/acoes\/estornar)?$/))) {
      const l = lancamentos.find((x) => x.id === m[1]);
      if (!l) return problema(res, 404, 'Lançamento não encontrado'), true;
      if (!m[2]) return json(res, comNomes(l)), true;
      if (l.origem !== 'MANUAL') return problema(res, 422, 'Este lançamento veio da automação: cancele a cobrança ou a despesa'), true;
      if (!corpo?.motivo?.trim()) return problema(res, 400, 'Informe o motivo do estorno'), true;
      return json(res, comNomes(estornar(l, corpo.motivo.trim(), corpo.data, autor)), 201), true;
    }

    // receitas
    if (r === '/cobrancas' && metodo === 'GET') {
      conferirVencimentos();
      return json(res, cobrancas.filter((c) => (!q('status') || c.status === q('status')) && (!q('empresaId') || c.empresaId === q('empresaId')) &&
        (!q('de') || c.vencimento >= q('de')) && (!q('ate') || c.vencimento <= q('ate')))
        .sort((a, b) => b.vencimento.localeCompare(a.vencimento)).map(cobrancaJson)), true;
    }
    if (r === '/cobrancas' && metodo === 'POST') {
      if (!(Number(corpo.valor) > 0)) return problema(res, 400, 'O valor precisa ser maior que zero'), true;
      const c = emitir({ empresaId: corpo.empresaId, tipo: 'AVULSA', competencia: (corpo.competencia || corpo.vencimento).slice(0, 7),
        descricao: corpo.descricao, valor: Number(corpo.valor), vencimento: corpo.vencimento, forma: corpo.forma, contaReceitaId: corpo.contaReceitaId });
      if (corpo.enviarAoBanco) c.erroEnvio = 'Nenhum banco configurado (simulação): ligue o Asaas em Configurações > Integrações';
      return json(res, cobrancaJson(c), 201), true;
    }
    if ((m = r.match(/^\/cobrancas\/([^/]+)(?:\/acoes\/(\w+))?$/))) {
      const c = cobrancas.find((x) => x.id === m[1]);
      if (!c) return problema(res, 404, 'Cobrança não encontrada'), true;
      if (!m[2]) return json(res, cobrancaJson(c)), true;
      if (m[2] === 'receber') return json(res, cobrancaJson(receber(c, { ...corpo, valorRecebido: Number(corpo.valorRecebido) }, autor))), true;
      if (m[2] === 'cancelar') {
        if (c.status === 'RECEBIDA') return problema(res, 422, 'Uma cobrança recebida não se cancela'), true;
        if (c.status === 'CANCELADA') return problema(res, 422, 'Esta cobrança já foi cancelada'), true;
        if (c.valorBaixado > 0) return problema(res, 422, 'Esta cobrança já tem baixa parcial: receba o saldo ou baixe como perda'), true;
        estornar(lancamentos.find((l) => l.id === c.lancamentoEmissaoId), `cobrança cancelada: ${corpo.motivo}`, hoje(), autor);
        Object.assign(c, { status: 'CANCELADA', motivoCancelamento: corpo.motivo, versao: c.versao + 1 });
        return json(res, cobrancaJson(c)), true;
      }
      if (m[2] === 'receber-parcial') {
        const v = centavos(Number(corpo.valorRecebido));
        const saldo = centavos(c.valor - c.valorBaixado);
        if (!(v > 0) || v >= saldo) return problema(res, 400, `Uma baixa parcial precisa ser menor que o saldo de ${saldo}`), true;
        lancar(corpo.data || hoje(), `Recebimento parcial: ${c.descricao}`, 'RECEBIMENTO', [
          { contaId: corpo.contaId ?? porPapel('BANCO_PADRAO').id, lado: 'D', valor: v }, { contaId: porPapel('CLIENTES').id, lado: 'C', valor: v },
        ], { origemId: c.id, autor });
        Object.assign(c, { valorBaixado: centavos(c.valorBaixado + v), versao: c.versao + 1 });
        return json(res, cobrancaJson(c)), true;
      }
      if (m[2] === 'desfazer-recebimento') {
        if (!corpo?.motivo?.trim()) return problema(res, 400, 'Conte por que o recebimento está sendo desfeito'), true;
        if (c.status !== 'RECEBIDA') return problema(res, 409, 'Só um recebimento registrado pode ser desfeito'), true;
        estornar(lancamentos.find((l) => l.id === c.lancamentoBaixaId), `recebimento desfeito: ${corpo.motivo}`, hoje(), autor);
        Object.assign(c, { status: c.vencimento < hoje() ? 'VENCIDA' : 'PENDENTE', recebidaEm: null, valorRecebido: null, tarifa: null,
          lancamentoBaixaId: null, versao: c.versao + 1 });
        return json(res, cobrancaJson(c)), true;
      }
      if (m[2] === 'baixar-perda') {
        if (c.vencimento >= hoje() || !['PENDENTE', 'VENCIDA'].includes(c.status)) return problema(res, 409, 'Só cobrança vencida pode ser baixada como perda'), true;
        const saldo = centavos(c.valor - c.valorBaixado);
        const l = lancar(hoje(), `Perda com cliente: ${c.descricao}`, 'PERDA', [
          { contaId: porPapel('PERDAS_COM_CLIENTES')?.id ?? porCodigo('4.2.2.03').id, lado: 'D', valor: saldo },
          { contaId: porPapel('CLIENTES').id, lado: 'C', valor: saldo },
        ], { origemId: c.id, autor });
        Object.assign(c, { status: 'PERDIDA', motivoCancelamento: corpo.motivo, lancamentoBaixaId: l.id, versao: c.versao + 1 });
        return json(res, cobrancaJson(c)), true;
      }
      if (m[2] === 'emitir-nota') {
        emitirNota(c, autor);
        return json(res, cobrancaJson(c)), true;
      }
      if (m[2] === 'enviar') {
        c.erroEnvio = 'Nenhum banco configurado (simulação): ligue o Asaas em Configurações > Integrações';
        return json(res, cobrancaJson(c)), true;
      }
    }
    if (r === '/faturamento/acoes/executar' && metodo === 'POST') {
      const geradas = faturar();
      return json(res, { geradas, enviadas: 0, errosDeEnvio: 0, recebidas: 0, canceladas: 0, vencidas: conferirVencimentos(),
        bancoConfigurado: false, notasEmitidas: 0, notasComErro: 0 }), true;
    }

    // notas fiscais
    if (r === '/notas-fiscais' && metodo === 'GET') {
      return json(res, notas.filter((n) => (!q('status') || n.status === q('status')) && (!q('empresaId') || n.empresaId === q('empresaId')))
        .sort((a, b) => b.criadoEm.localeCompare(a.criadoEm) || (b.numero ?? '').localeCompare(a.numero ?? ''))), true;
    }
    if (r === '/notas-fiscais/acoes/sincronizar' && metodo === 'POST') return res.writeHead(204).end(), true;
    if ((m = r.match(/^\/notas-fiscais\/([^/]+)(\/acoes\/cancelar)?$/))) {
      const n = notas.find((x) => x.id === m[1]);
      if (!n) return problema(res, 404, 'Nota fiscal não encontrada'), true;
      if (!m[2]) return json(res, n), true;
      if (!corpo?.motivo?.trim()) return problema(res, 400, 'Motivo do cancelamento obrigatório'), true;
      if (['CANCELADA', 'CANCELANDO'].includes(n.status)) return problema(res, 409, 'A nota já está cancelada ou em cancelamento'), true;
      if (n.lancamentoTributosId) estornar(lancamentos.find((l) => l.id === n.lancamentoTributosId), 'nota fiscal cancelada', hoje(), autor);
      Object.assign(n, { status: 'CANCELADA', motivoCancelamento: corpo.motivo, atualizadoEm: agora() });
      return json(res, n), true;
    }
    if (r === '/configuracao/nfse' && metodo === 'GET') return json(res, nfse, 200, { ETag: `"${nfse.versao}"` }), true;
    if (r === '/configuracao/nfse' && metodo === 'PUT') {
      if (versaoPedida !== nfse.versao) return problema(res, 412, 'Outra pessoa alterou as regras. Recarregue e tente de novo.'), true;
      if (corpo.iss < 0 || corpo.iss > 5) return problema(res, 400, 'ISS deve ficar entre 0% e 5%'), true;
      if (corpo.ativa && !corpo.servicoMunicipalId && !corpo.servicoMunicipalCodigo) return problema(res, 400, 'Para emitir notas, informe o serviço municipal (id da lista do Asaas ou código do serviço)'), true;
      Object.assign(nfse, corpo, { emissorConfigurado: true, atualizadoEm: agora(), atualizadoPor: autor, versao: nfse.versao + 1 });
      return json(res, nfse, 200, { ETag: `"${nfse.versao}"` }), true;
    }

    // fechamento
    if (r === '/fechamento' && metodo === 'GET') return json(res, fechamento()), true;
    if (r === '/fechamento/bloqueio' && metodo === 'PUT') {
      const minimo = Math.max(0, ...[...exercicios.values()].filter((e) => e.situacao === 'ENCERRADO').map((e) => e.ano));
      if (minimo && (!corpo.ate || corpo.ate < `${minimo}-12-31`)) return problema(res, 422, `O exercício de ${minimo} está encerrado: para lançar antes de 01/01/${minimo + 1}, reabra o exercício`), true;
      if (corpo.ate && corpo.ate > hoje()) return problema(res, 400, 'Não dá para fechar um período que ainda não terminou'), true;
      bloqueadoAte = corpo.ate || null;
      return json(res, fechamento()), true;
    }
    if ((m = r.match(/^\/fechamento\/exercicios\/(\d{4})\/acoes\/(encerrar|reabrir)$/))) {
      const ano = Number(m[1]);
      const linha = fechamento().exercicios.find((e) => e.ano === ano);
      if (!linha) return problema(res, 422, `Não há lançamentos em ${ano}`), true;
      if (m[2] === 'encerrar') {
        if (!linha.podeEncerrar) return problema(res, 422, linha.motivoSemEncerrar ?? `O exercício de ${ano} já está encerrado`), true;
        exercicios.set(ano, { ano, situacao: 'ENCERRADO', resultado: linha.resultado, encerradoEm: agora(), encerradoPor: autor,
          reabertoEm: null, reabertoPor: null, motivoReabertura: null, lancamentoId: null });
        if (!bloqueadoAte || bloqueadoAte < `${ano}-12-31`) bloqueadoAte = `${ano}-12-31`;
      } else {
        if (!corpo?.motivo?.trim()) return problema(res, 400, 'Conte por que o exercício está sendo reaberto'), true;
        if (!linha.podeReabrir) return problema(res, 422, `Só o último exercício encerrado pode ser reaberto`), true;
        Object.assign(exercicios.get(ano), { situacao: 'REABERTO', reabertoEm: agora(), reabertoPor: autor, motivoReabertura: corpo.motivo });
        if (bloqueadoAte && bloqueadoAte >= `${ano}-01-01`) bloqueadoAte = `${ano - 1}-12-31`;
      }
      return json(res, fechamento().exercicios.find((e) => e.ano === ano)), true;
    }
    if (r === '/adimplencia') return json(res, adimplencia()), true;

    // despesas
    if (r === '/despesas' && metodo === 'GET') {
      return json(res, despesas.filter((d) => (!q('status') || d.status === q('status')) && (!q('de') || d.vencimento >= q('de')) &&
        (!q('ate') || d.vencimento <= q('ate'))).sort((a, b) => b.vencimento.localeCompare(a.vencimento)).map(despesaJson)), true;
    }
    if (r === '/despesas' && metodo === 'POST') return json(res, despesaJson(registrarDespesa(corpo, autor)), 201), true;
    if ((m = r.match(/^\/despesas\/([^/]+)\/acoes\/(pagar|cancelar|desfazer-pagamento)$/))) {
      const d = despesas.find((x) => x.id === m[1]);
      if (!d) return problema(res, 404, 'Despesa não encontrada'), true;
      if (m[2] === 'desfazer-pagamento') {
        if (!corpo?.motivo?.trim()) return problema(res, 400, 'Conte por que o pagamento está sendo desfeito'), true;
        if (d.status !== 'PAGA') return problema(res, 409, 'Só uma despesa paga pode ter o pagamento desfeito'), true;
        const l = lancamentos.find((x) => x.origem === 'PAGAMENTO' && x.origemId === d.id && !x.estornadoPor);
        if (l) estornar(l, `pagamento desfeito: ${corpo.motivo}`, hoje(), autor);
        Object.assign(d, { status: 'PENDENTE', pagaEm: null, contaPagamentoId: null, versao: d.versao + 1 });
        return json(res, despesaJson(d)), true;
      }
      if (m[2] === 'pagar') return json(res, despesaJson(pagar(d, corpo.data, corpo.contaId, autor))), true;
      if (d.status !== 'PENDENTE') return problema(res, 422, 'Só uma despesa a pagar pode ser cancelada'), true;
      estornar(lancamentos.find((l) => l.id === d.lancamentoId), 'despesa cancelada', hoje(), autor);
      Object.assign(d, { status: 'CANCELADA', versao: d.versao + 1 });
      return json(res, despesaJson(d)), true;
    }

    // configuração
    if (r === '/configuracao' && metodo === 'GET') return json(res, configJson(), 200, { ETag: `"${config.versao}"` }), true;
    if (r === '/configuracao' && metodo === 'PUT') {
      if (versaoPedida !== config.versao) return problema(res, 412, 'Outra pessoa alterou as regras. Recarregue e tente de novo.'), true;
      if (corpo.diaVencimento < 1 || corpo.diaVencimento > 28) return problema(res, 400, 'O dia de vencimento vai de 1 a 28'), true;
      if (corpo.multaPercentual > 2) return problema(res, 400, 'A multa por atraso é de no máximo 2% (CDC, art. 52)'), true;
      Object.assign(config, { diaVencimento: corpo.diaVencimento, antecedenciaDias: corpo.antecedenciaDias, forma: corpo.forma,
        multaPercentual: corpo.multaPercentual, jurosMensal: corpo.jurosMensal, faturarDesde: corpo.faturarDesde,
        envioAutomatico: corpo.envioAutomatico, atualizadoEm: agora(), atualizadoPor: autor, versao: config.versao + 1 });
      return json(res, configJson(), 200, { ETag: `"${config.versao}"` }), true;
    }

    // relatórios
    if (r === '/relatorios/livro-caixa') {
      const [de, ate] = periodo();
      return json(res, razao(q('contaId') ? [q('contaId')] : disponibilidades(), 'DEVEDORA', de, ate)), true;
    }
    if (r === '/relatorios/razao') {
      const c = porId(q('contaId'));
      if (!c) return problema(res, 404, 'Conta não encontrada'), true;
      const [de, ate] = periodo();
      return json(res, razao(analiticasSob(c).map((x) => x.id), c.natureza, de, ate)), true;
    }
    if (r === '/relatorios/balancete') { const [de, ate] = periodo(); return json(res, balancete(de, ate, q('comZeradas') === 'true')), true; }
    if (r === '/relatorios/balanco') return json(res, balanco(q('ate') || hoje())), true;
    if (r === '/relatorios/dre') { const [de, ate] = periodo(); return json(res, dre(de, ate)), true; }
    if (r === '/relatorios/fluxo-de-caixa') { const [de, ate] = periodo(); return json(res, fluxoDeCaixa(de, ate)), true; }
  } catch (e) {
    return problema(res, 422, e.message), true;
  }
  return problema(res, 404, `Rota não simulada: ${metodo} ${p}`), true;
}
