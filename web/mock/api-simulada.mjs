// API simulada para ver o layout das duas faces sem subir BFF, Auth Server, Core API nem Postgres.
// Uso: npm run dev:service-manager  (ou dev:smart-cloud), na pasta web. Detalhes em web/mock/README.md.
// Os dados ficam em memória: o que você cadastra vale até parar o processo.
import { createServer } from 'node:http';
import { randomUUID } from 'node:crypto';
import { contratosEmAndamento, resumosParaOPainel, rotasDeContratos } from './contratos-simulados.mjs';
import { rotasDeConfiguracoes, usuarios as usuariosDoTime } from './configuracoes-simuladas.mjs';
import { receberCaptura, rotasDeVendas } from './vendas-simuladas.mjs';
import { rotasDeAgenda } from './agenda-simulada.mjs';
import { faturasDaEmpresa, rotasDoFinanceiro } from './financeiro-simulado.mjs';
import { alertar, rotasDeNotificacoes } from './notificacoes-simuladas.mjs';
import { atorDaRequisicao, rotasDeSessao } from './sessoes-simuladas.mjs';

const PORTA_TIME = 3901; // Service Manager (usuário do time Performa)
const PORTA_CLIENTE = 3902; // Smart Cloud (usuário de cliente)
const ATRASO_MS = Number(process.env.MOCK_ATRASO_MS ?? 250); // para ver os esqueletos de carregamento

const agora = () => new Date().toISOString();
const diasAtras = (d) => new Date(Date.now() - d * 86_400_000).toISOString();

const endereco = (tipo, o = {}) => ({
  tipo, cep: '01310100', logradouro: 'Avenida Paulista', numero: '1000', complemento: 'cj 52',
  bairro: 'Bela Vista', municipio: 'São Paulo', codigoIbge: '3550308', uf: 'SP', ...o,
});

let versao = 1;
const empresa = (id, razaoSocial, nomeFantasia, documento, estagio, segmento, o = {}) => ({
  id, razaoSocial, nomeFantasia, documento, tipoPessoa: documento.length === 14 ? 'PJ' : 'PF', estagio, segmento,
  porte: 'ME', qtdUsuarios: 15, origem: 'INDICACAO', inscricaoEstadual: null, inscricaoMunicipal: null,
  enderecos: [endereco('SEDE')], criadoEm: diasAtras(30), atualizadoEm: diasAtras(2 + ((versao * 9) % 26)), versao: versao++, ...o,
});

const empresas = [
  // Empresa do usuário do Smart Cloud: cadastro pela metade, para ver as pendências.
  empresa('e1', 'Silva & Moraes Sociedade de Advogados', 'Silva Moraes Advocacia', '12345678000195', 'DIAGNOSTICO', 'ADVOCACIA',
    { qtdUsuarios: null, inscricaoMunicipal: '1234567', enderecos: [endereco('SEDE', { codigoIbge: null })] }),
  empresa('e2', 'Clínica Odontológica Sorriso Pleno Ltda', 'Sorriso Pleno', '23456789000110', 'PROPOSTA', 'CLINICA',
    { origem: 'CONTADOR_PARCEIRO', enderecos: [endereco('SEDE', { cep: '13015100', logradouro: 'Rua Barão de Jaguara', numero: '700', complemento: null, bairro: 'Centro', municipio: 'Campinas', codigoIbge: '3509502' })] }),
  empresa('e3', 'Alfa Corretora de Seguros Ltda', null, '34567890000123', 'ONBOARDING', 'CORRETORA',
    { porte: 'EPP', qtdUsuarios: 32, enderecos: [endereco('SEDE'), endereco('COBRANCA', { numero: '2000', complemento: 'sala 3' })] }),
  empresa('e4', 'Beta Contabilidade e Consultoria Empresarial Eireli', 'Beta Contábil', '45678901000134', 'ATIVO', 'OUTRO', { origem: 'SITE' }),
  empresa('e5', 'Gama Clínica Médica Ltda', 'Gama Saúde', '56789012000145', 'LEAD', 'CLINICA', { qtdUsuarios: null, origem: 'REDES_SOCIAIS', enderecos: [] }),
  empresa('e6', 'Maria Aparecida Souza', null, '12345678909', 'SUSPENSO', 'ADVOCACIA', { porte: 'MEI', qtdUsuarios: 2 }),
  empresa('e7', 'Delta Advogados Associados', 'Delta Advocacia', '67890123000156', 'ATIVO', 'ADVOCACIA', { porte: 'EPP', qtdUsuarios: 40 }),
  empresa('e8', 'Épsilon Corretora de Imóveis Ltda', 'Épsilon Imóveis', '78901234000167', 'LEAD', 'CORRETORA', { origem: 'PROSPECCAO', qtdUsuarios: null }),
  empresa('e9', 'Zeta Fisioterapia e Pilates Ltda', 'Zeta Fisio', '89012345000178', 'DIAGNOSTICO', 'CLINICA', { qtdUsuarios: 8 }),
  empresa('e10', 'Ômega Serviços Administrativos Ltda', null, '90123456000189', 'ENCERRADO', 'OUTRO', { qtdUsuarios: 5 }),
];

// Responsável Performa de cada empresa: Thiago (u-time, o usuário do login simulado), Mariana ou ninguém.
const MARIANA = usuariosDoTime[1].id;
const RESPONSAVEIS = { e1: 'u-time', e2: MARIANA, e3: 'u-time', e4: MARIANA, e7: 'u-time', e8: 'u-time', e9: MARIANA };
for (const e of empresas) e.responsavelId = RESPONSAVEIS[e.id] ?? null;

const contato = (empresaId, nome, cargo, papeis, o = {}) => {
  const usuario = nome.split(' ')[0].normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
  return {
    id: randomUUID(), empresaId, nome, cargo, papeis, cpf: null, email: `${usuario}@exemplo.com.br`,
    telefone: '1133334444', whatsapp: '11999998888', usuario: false, consentimentoComunicacaoEm: diasAtras(10),
    criadoEm: diasAtras(20), atualizadoEm: diasAtras(5), versao: 1, ...o,
  };
};

const contatos = [
  contato('e1', 'Carla Moraes', 'Sócia administradora', ['FOCAL', 'DECISOR'], { usuario: true }),
  contato('e1', 'Roberto Lima', 'Gerente financeiro', ['FINANCEIRO'], { whatsapp: null, usuario: true }),
  contato('e1', 'Ana Paula Ribeiro de Albuquerque Nogueira', 'Analista de TI', ['TECNICO'], { telefone: null, email: 'ana@exemplo.com.br', usuario: true }),
  contato('e2', 'Dra. Juliana Costa', 'Diretora clínica', ['FOCAL', 'SIGNATARIO', 'DECISOR'], { cpf: '52998224725', usuario: true }),
  contato('e3', 'Marcos Andrade', 'Sócio', ['FOCAL', 'SIGNATARIO'], { cpf: '11144477735' }),
  contato('e3', 'Patrícia Alves', 'Financeiro', ['FINANCEIRO']),
  contato('e4', 'Fernando Beta', 'Sócio-diretor', ['FOCAL', 'SIGNATARIO', 'DECISOR', 'FINANCEIRO']),
  contato('e7', 'Luiza Delta', 'Sócia', ['FOCAL', 'SIGNATARIO']),
  contato('e9', 'Rafael Souza', 'Proprietário', ['FOCAL', 'DECISOR']),
];

const historico = {
  e1: [
    { acao: 'EMPRESA_CRIADA', recurso: 'empresa', recursoId: 'e1', atorId: 'u-time', atorTipo: 'OPERADOR', detalhes: {}, em: diasAtras(30) },
    { acao: 'CONTATO_CRIADO', recurso: 'contato', recursoId: null, atorId: 'u-time', atorTipo: 'OPERADOR', detalhes: { nome: 'Carla Moraes' }, em: diasAtras(29) },
    { acao: 'ESTAGIO_ALTERADO', recurso: 'empresa', recursoId: 'e1', atorId: 'u-time', atorTipo: 'OPERADOR', detalhes: { de: 'LEAD', para: 'DIAGNOSTICO' }, em: diasAtras(20) },
    { acao: 'EMPRESA_ATUALIZADA', recurso: 'empresa', recursoId: 'e1', atorId: 'u-cliente', atorTipo: 'CLIENTE', detalhes: { campos: ['nomeFantasia'] }, em: diasAtras(2) },
  ],
};

// Consultas de CNPJ e CEP: qualquer número válido devolve um cadastro de exemplo. CNPJ de empresa já cadastrada
// devolve os dados dela (como a Receita devolveria), para "Atualizar com a Receita" fazer sentido no Editar cadastro.
const consultaCep = (cep) => ({ cep, logradouro: 'Avenida Brigadeiro Faria Lima', numero: null, complemento: null,
  bairro: 'Itaim Bibi', municipio: 'São Paulo', codigoIbge: '3550308', uf: 'SP' });
function consultaCnpj(cnpj) {
  const e = empresas.find((x) => x.documento === cnpj);
  const sede = e?.enderecos?.find((x) => x.tipo === 'SEDE');
  if (e) {
    return { cnpj, razaoSocial: e.razaoSocial.toUpperCase(), nomeFantasia: e.nomeFantasia, porte: e.porte,
      situacaoCadastral: 'ATIVA', endereco: sede ? { ...sede, tipo: undefined } : { ...consultaCep('04538133'), numero: '3477' },
      fonte: 'API simulada' };
  }
  return { cnpj, razaoSocial: 'Empresa de Exemplo Serviços Ltda', nomeFantasia: 'Exemplo', porte: 'ME',
    situacaoCadastral: 'ATIVA', endereco: { ...consultaCep('04538133'), numero: '3477' }, fonte: 'API simulada' };
}

function registrar(empresaId, acao, recurso, recursoId, ator, detalhes = {}) {
  (historico[empresaId] ??= []).push({ acao, recurso, recursoId, atorId: ator.usuarioId, atorTipo: ator.tenantType, detalhes, em: agora() });
}

function problema(res, status, detail) {
  res.writeHead(status, { 'content-type': 'application/problem+json' });
  res.end(JSON.stringify({ status, detail }));
}

function json(res, corpo, status = 200, extra = {}) {
  res.writeHead(status, { 'content-type': 'application/json', ...extra });
  res.end(corpo === undefined ? '' : JSON.stringify(corpo));
}

async function lerCorpo(req) {
  let texto = '';
  for await (const parte of req) texto += parte;
  return texto ? JSON.parse(texto) : null;
}

function rotasDeContatos(req, res, empresaId, resto, corpo, ator) {
  const daEmpresa = () => contatos.filter((c) => c.empresaId === empresaId);
  if (!resto && req.method === 'GET') return json(res, daEmpresa());
  if (!resto && req.method === 'POST') {
    const c = { ...contato(empresaId, corpo.nome, corpo.cargo, corpo.papeis), ...corpo, id: randomUUID(), empresaId,
      consentimentoComunicacaoEm: corpo.consentimentoComunicacao ? agora() : null, criadoEm: agora(), atualizadoEm: agora() };
    delete c.consentimentoComunicacao;
    contatos.push(c);
    registrar(empresaId, 'CONTATO_CRIADO', 'contato', c.id, ator, { nome: c.nome });
    return json(res, c, 201);
  }
  const c = daEmpresa().find((x) => x.id === resto);
  if (!c) return problema(res, 404, 'Contato não encontrado.');
  if (req.method === 'PUT') {
    const { consentimentoComunicacao, ...dados } = corpo;
    Object.assign(c, dados, { consentimentoComunicacaoEm: consentimentoComunicacao ? (c.consentimentoComunicacaoEm ?? agora()) : null,
      atualizadoEm: agora(), versao: c.versao + 1 });
    registrar(empresaId, 'CONTATO_ATUALIZADO', 'contato', c.id, ator, { nome: c.nome });
    return json(res, c);
  }
  if (req.method === 'DELETE') {
    contatos.splice(contatos.indexOf(c), 1);
    registrar(empresaId, 'CONTATO_REMOVIDO', 'contato', c.id, ator, { nome: c.nome });
    return json(res, undefined, 204);
  }
  return problema(res, 405, 'Método não simulado.');
}

function atualizarEmpresa(e, dados, ator) {
  const campos = Object.keys(dados).filter((k) => JSON.stringify(dados[k]) !== JSON.stringify(e[k]));
  Object.assign(e, dados, { atualizadoEm: agora(), versao: e.versao + 1 });
  registrar(e.id, 'EMPRESA_ATUALIZADA', 'empresa', e.id, ator, { campos });
  return e;
}

const LIMITES = { diasParada: 14, diasSemAceite: 7 };
const diasDesde = (iso) => Math.max(0, Math.floor((Date.now() - Date.parse(iso)) / 86400000));

/** Mesma regra do PainelService / SituacaoNoCiclo da Core API. */
function empresasNoCiclo() {
  const emAndamento = contratosEmAndamento();
  const resumos = resumosParaOPainel();
  return empresas
    .filter((e) => ['LEAD', 'DIAGNOSTICO', 'PROPOSTA', 'ONBOARDING'].includes(e.estagio))
    .map((e) => {
      const papeis = new Set(contatos.filter((c) => c.empresaId === e.id && !c.removido).flatMap((c) => c.papeis));
      const contratos = emAndamento[e.id] ?? new Set();
      const sede = e.enderecos.find((x) => x.tipo === 'SEDE');
      const pendencias = [
        !sede?.codigoIbge && 'sede', !(e.qtdUsuarios > 0) && 'usuarios',
        !papeis.has('FOCAL') && 'focal', !papeis.has('SIGNATARIO') && 'signatario',
      ].filter(Boolean);
      const proximoPasso = contratos.has('AGUARDANDO_ASSINATURA') ? 'ACEITE_DO_CONTRATO'
        : contratos.has('ASSINADO') ? 'INICIO_DA_VIGENCIA'
        : pendencias.length ? 'COMPLETAR_CADASTRO'
        : contratos.has('RASCUNHO') ? 'ENVIAR_CONTRATO'
        : ['PROPOSTA', 'ONBOARDING'].includes(e.estagio) ? 'CRIAR_CONTRATO' : 'AVANCAR_ESTAGIO';
      const c = resumos.find((r) => r.empresaId === e.id && r.status === 'AGUARDANDO_ASSINATURA')
        ?? resumos.find((r) => r.empresaId === e.id && r.status === 'ASSINADO');
      return {
        id: e.id, razaoSocial: e.razaoSocial, nomeFantasia: e.nomeFantasia, estagio: e.estagio, responsavelId: e.responsavelId ?? null,
        atualizadoEm: e.atualizadoEm, diasParada: diasDesde(e.atualizadoEm), pendencias,
        comQuem: ['ACEITE_DO_CONTRATO', 'COMPLETAR_CADASTRO'].includes(proximoPasso) ? 'CLIENTE' : 'TIME', proximoPasso,
        contrato: c ? { id: c.id, numero: c.numero, status: c.status, desde: c.desde, diasNoStatus: diasDesde(c.desde), vigenciaInicio: c.vigenciaInicio } : null,
      };
    })
    .sort((a, b) => b.diasParada - a.diasParada || b.pendencias.length - a.pendencias.length);
}

function porEstagio() {
  const contagem = {};
  for (const e of empresas) contagem[e.estagio] = (contagem[e.estagio] ?? 0) + 1;
  return contagem;
}

function painel() {
  const linhas = empresasNoCiclo();
  const porResponsavel = {};
  for (const l of linhas) porResponsavel[l.comQuem] = (porResponsavel[l.comQuem] ?? 0) + 1;
  return { geradoEm: agora(), limites: LIMITES, porEstagio: porEstagio(), porResponsavel, empresas: linhas };
}

/**
 * Aba Números. Sem histórico de estágios na simulação: tempos médios e entradas são exemplos proporcionais ao
 * período; o resto sai dos dados simulados, com a mesma regra da Core API.
 */
function numeros(dias, comFinanceiro) {
  const noCiclo = empresasNoCiclo();
  const pendencias = {};
  for (const l of noCiclo) for (const p of l.pendencias) pendencias[p] = (pendencias[p] ?? 0) + 1;
  const escala = (n) => Math.max(0, Math.round((n * dias) / 30));
  const resumos = resumosParaOPainel();
  const inicio = Date.now() - dias * 86_400_000;
  const soma = (lista, campo) => Math.round(lista.reduce((t, c) => t + c[campo], 0) * 100) / 100;
  const ativos = resumos.filter((c) => c.status === 'ATIVO');
  const novos = ativos.filter((c) => c.ativadoEm && Date.parse(c.ativadoEm) >= inicio);
  return {
    geradoEm: agora(), dias, limites: LIMITES, porEstagio: porEstagio(),
    tempoMedioPorEstagio: { LEAD: 4.2, DIAGNOSTICO: 6.5, PROPOSTA: 11.3, ONBOARDING: 2.1 },
    entradasPorEstagio: { LEAD: escala(6), DIAGNOSTICO: escala(4), PROPOSTA: escala(3), ONBOARDING: escala(2), ATIVO: novos.length,
      SUSPENSO: dias >= 90 ? 1 : 0, ENCERRADO: dias >= 365 ? 1 : 0 },
    cicloMedioDias: novos.length ? 23.5 : null, ciclosConcluidos: novos.length,
    pendencias, noCiclo: noCiclo.length, semResponsavel: noCiclo.filter((l) => !l.responsavelId).length,
    paradas: noCiclo.filter((l) => l.diasParada >= LIMITES.diasParada).length,
    contratos: {
      aguardandoAceite: resumos.filter((c) => c.status === 'AGUARDANDO_ASSINATURA').length,
      semAceiteHaMaisDe: resumos.filter((c) => c.status === 'AGUARDANDO_ASSINATURA' && diasDesde(c.desde) >= LIMITES.diasSemAceite).length,
      aguardandoVigencia: resumos.filter((c) => c.status === 'ASSINADO').length,
      ativos: ativos.length,
    },
    receita: comFinanceiro ? {
      mensalContratada: soma(ativos, 'valorMensal'), mensalNova: soma(novos, 'valorMensal'),
      implantacao: soma(novos, 'valorImplantacao'), mensalAAtivar: soma(resumos.filter((c) => c.status === 'ASSINADO'), 'valorMensal'),
    } : null,
  };
}

/**
 * Permissão que cada rota exige, como os @PreAuthorize da Core API (e o PERFORMA_ADMIN do Auth Server para
 * /usuarios). A primeira regra que casar vale; rota sem regra só exige estar logado. Uma lista de permissões
 * vale como hasAnyAuthority.
 */
const LER = ['GET'];
const REGRAS = [
  ['OPERADOR', LER, /^\/api\/v1\/consultas\/cnpj\//, ['clientes:criar', 'clientes:editar', 'configuracoes:editar']],
  ['OPERADOR', LER, /^\/api\/v1\/consultas\/cep\//, 'clientes:editar'],
  ['CLIENTE', LER, /^\/api\/v1\/consultas\/cnpj\//, 'clientes:criar'],
  ['CLIENTE', LER, /^\/api\/v1\/consultas\/cep\//, 'minha-empresa:editar'],
  ['OPERADOR', LER, /^\/api\/v1\/painel(\/numeros)?$/, 'clientes:ler'],
  ['OPERADOR', LER, /^\/api\/v1\/empresas\/[^/]+\/contatos/, 'contatos:ler'],
  ['OPERADOR', null, /^\/api\/v1\/empresas\/[^/]+\/contatos/, 'contatos:editar'],
  ['OPERADOR', null, /^\/api\/v1\/empresas\/[^/]+\/contratos\/[^/]+\/acoes\/ativar$/, 'contratos:ativar'],
  ['OPERADOR', LER, /^\/api\/v1\/(empresas\/[^/]+\/)?contratos/, 'contratos:ler'],
  ['OPERADOR', null, /^\/api\/v1\/(empresas\/[^/]+\/)?contratos/, 'contratos:editar'],
  ['OPERADOR', LER, /^\/api\/v1\/empresas/, 'clientes:ler'],
  ['OPERADOR', ['POST'], /^\/api\/v1\/empresas$/, 'clientes:criar'],
  ['OPERADOR', null, /^\/api\/v1\/empresas/, 'clientes:editar'],
  ['OPERADOR', ['GET', 'POST'], /^\/api\/v1\/modelos(\/variaveis|\/pre-visualizacao|\/[^/]+)?$/, 'modelos:ler', (m, p) => m === 'GET' || p.endsWith('/pre-visualizacao')],
  ['OPERADOR', null, /^\/api\/v1\/modelos/, 'modelos:editar'],
  ['OPERADOR', LER, /^\/api\/v1\/catalogo/, 'catalogo:ler'],
  ['OPERADOR', null, /^\/api\/v1\/catalogo/, 'catalogo:editar'],
  ['OPERADOR', LER, /^\/api\/v1\/configuracoes/, 'configuracoes:ler'],
  ['OPERADOR', null, /^\/api\/v1\/configuracoes/, 'configuracoes:editar'],
  ['OPERADOR', LER, /^\/api\/v1\/usuarios\/time$/, null],
  ['OPERADOR', null, /^\/api\/v1\/usuarios/, 'usuarios:gerenciar'],
  ['OPERADOR', ['POST'], /^\/api\/v1\/vendas\/leads\/[^/]+\/acoes\/converter$/, 'clientes:criar', (m, p, a) => a.permissoes.includes('vendas:editar')],
  ['OPERADOR', LER, /^\/api\/v1\/vendas/, 'vendas:ler'],
  ['OPERADOR', null, /^\/api\/v1\/vendas/, 'vendas:editar'],
  ['OPERADOR', ['PUT'], /^\/api\/v1\/financeiro\/(contas|configuracao|fechamento)/, 'financeiro:configurar'],
  ['OPERADOR', ['POST'], /^\/api\/v1\/financeiro\/fechamento/, 'financeiro:configurar'],
  ['OPERADOR', ['POST', 'DELETE'], /^\/api\/v1\/financeiro\/contas/, 'financeiro:configurar'],
  ['OPERADOR', LER, /^\/api\/v1\/financeiro/, 'financeiro:ler'],
  ['OPERADOR', null, /^\/api\/v1\/financeiro/, 'financeiro:editar'],
  ['OPERADOR', null, /^\/api\/v1\/agenda/, 'agenda:usar'],
  ['CLIENTE', null, /^\/api\/v1\/agenda/, 'agenda:usar'],
  ['OPERADOR', null, /^\/api\/v1\/notificacoes\/(canais|lembretes)/, 'lembretes:usar'],
  ['OPERADOR', LER, /^\/api\/v1\/notificacoes/, 'configuracoes:ler'],
  ['OPERADOR', null, /^\/api\/v1\/notificacoes/, 'configuracoes:editar'],
  ['OPERADOR', LER, /^\/api\/v1\/telefonia\/minha-linha$/, 'telefonia:usar'],
  ['OPERADOR', LER, /^\/api\/v1\/telefonia/, 'configuracoes:ler'],
  ['OPERADOR', null, /^\/api\/v1\/telefonia/, 'configuracoes:editar'],
  ['CLIENTE', ['POST'], /^\/api\/v1\/minha-empresa\/contratos\/[^/]+\/acoes\//, 'contratos:aceitar'],
  ['CLIENTE', LER, /^\/api\/v1\/minha-empresa\/faturas/, 'minha-empresa:financeiro'],
  ['CLIENTE', LER, /^\/api\/v1\/minha-empresa/, 'minha-empresa:ler'],
  ['CLIENTE', null, /^\/api\/v1\/minha-empresa/, 'minha-empresa:editar'],
];

function permissaoExigida(ator, metodo, p) {
  for (const [tipo, metodos, rota, permissao, casa] of REGRAS) {
    if (tipo !== ator.tenantType || (metodos && !metodos.includes(metodo)) || !rota.test(p)) continue;
    if (casa && !casa(metodo, p, ator)) continue;
    return permissao;
  }
  return null;
}

async function api(req, res, ator) {
  const url = new URL(req.url, 'http://localhost');
  const p = url.pathname;
  const corpo = ['POST', 'PUT'].includes(req.method) ? await lerCorpo(req) : null;
  let m;

  if (p === '/api/v1/me') return json(res, ator);
  const exigida = permissaoExigida(ator, req.method, p);
  if (exigida && ![exigida].flat().some((x) => ator.permissoes.includes(x))) {
    return problema(res, 403, `Sem permissão (${[exigida].flat().join(' ou ')}).`);
  }
  if ((m = p.match(/^\/api\/v1\/consultas\/cep\/(\d{8})$/))) return json(res, consultaCep(m[1]));
  if ((m = p.match(/^\/api\/v1\/consultas\/cnpj\/(\d{14})$/))) return json(res, consultaCnpj(m[1]));
  if (rotasDeContratos({ req, res, corpo, ator, url, json, problema, registrar, empresas, contatos })) return;
  if (ator.tenantType === 'OPERADOR' && rotasDeVendas({ req, res, corpo, ator, url, json, problema, empresas })) return;
  if (ator.tenantType === 'OPERADOR' && rotasDoFinanceiro({ req, res, corpo, ator, url, json, problema, empresas })) return;
  if (rotasDeConfiguracoes({ req, res, corpo, ator, url, json, problema })) return;
  if (rotasDeAgenda({ req, res, ator, url, json, problema })) return;
  if (rotasDeNotificacoes({ req, res, corpo, ator, url, json, problema, empresas })) return;

  if (ator.tenantType === 'CLIENTE') {
    const minha = empresas.find((e) => e.id === ator.tenantId);
    if (!minha) return problema(res, 404, 'Empresa não encontrada.');
    if (p === '/api/v1/minha-empresa' && req.method === 'GET') return json(res, { ...minha, responsavelId: null });
    if (p === '/api/v1/minha-empresa' && req.method === 'PUT') return json(res, atualizarEmpresa(minha, corpo, ator));
    if ((m = p.match(/^\/api\/v1\/minha-empresa\/contatos\/?(.*)$/))) return rotasDeContatos(req, res, minha.id, m[1], corpo, ator);
    if (p === '/api/v1/minha-empresa/faturas' && req.method === 'GET') return json(res, faturasDaEmpresa(minha.id, empresas));
    return problema(res, 403, 'Não permitido para usuário de cliente.');
  }

  if (p === '/api/v1/painel' && req.method === 'GET') return json(res, painel());
  if (p === '/api/v1/painel/numeros' && req.method === 'GET') {
    const dias = Number(url.searchParams.get('dias') ?? 30);
    if (![7, 30, 90, 365].includes(dias)) return problema(res, 400, 'Período inválido: use 7, 30, 90 ou 365 dias');
    return json(res, numeros(dias, ator.permissoes.includes('painel:financeiro')));
  }
  if (p === '/api/v1/empresas' && req.method === 'GET') {
    const busca = (url.searchParams.get('busca') ?? '').toLowerCase();
    const numeros = busca.replace(/\D/g, '');
    const estagio = url.searchParams.get('estagio');
    return json(res, empresas.filter((e) =>
      (!estagio || e.estagio === estagio) &&
      (!busca || e.razaoSocial.toLowerCase().includes(busca) || (e.nomeFantasia ?? '').toLowerCase().includes(busca) ||
        (numeros && e.documento.includes(numeros)))));
  }
  if (p === '/api/v1/empresas' && req.method === 'POST') {
    const documento = corpo.documento.replace(/\D/g, '');
    if (empresas.some((e) => e.documento === documento)) return problema(res, 409, 'Já existe uma empresa com este documento.');
    const e = { ...corpo, documento, id: randomUUID(), tipoPessoa: documento.length === 14 ? 'PJ' : 'PF', estagio: 'LEAD',
      responsavelId: ator.usuarioId,
      criadoEm: agora(), atualizadoEm: agora(), versao: 1 };
    empresas.unshift(e);
    registrar(e.id, 'EMPRESA_CRIADA', 'empresa', e.id, ator);
    return json(res, e, 201);
  }
  if ((m = p.match(/^\/api\/v1\/empresas\/([^/]+)(\/.*)?$/))) {
    const e = empresas.find((x) => x.id === m[1]);
    if (!e) return problema(res, 404, 'Empresa não encontrada.');
    const resto = m[2] ?? '';
    if (!resto && req.method === 'GET') return json(res, e);
    if (!resto && req.method === 'PUT') return json(res, atualizarEmpresa(e, corpo, ator));
    if (resto === '/acoes/mudar-estagio') {
      const de = e.estagio;
      Object.assign(e, { estagio: corpo.estagio, atualizadoEm: agora(), versao: e.versao + 1 });
      registrar(e.id, 'ESTAGIO_ALTERADO', 'empresa', e.id, ator, { de, para: corpo.estagio, ...(corpo.motivo ? { motivo: corpo.motivo } : {}) });
      if (corpo.estagio === 'SUSPENSO' || corpo.estagio === 'ENCERRADO') {
        alertar('EMPRESA_SUSPENSA_OU_ENCERRADA', `${e.razaoSocial} foi ${corpo.estagio === 'SUSPENSO' ? 'suspensa' : 'encerrada'}`,
          corpo.motivo ? `Motivo: ${corpo.motivo}` : 'Sem motivo informado.');
      }
      return json(res, e);
    }
    if (resto === '/responsavel' && req.method === 'PUT') {
      const de = e.responsavelId ?? null;
      const para = corpo.responsavelId || null;
      if (de !== para) {
        Object.assign(e, { responsavelId: para, versao: e.versao + 1 });
        registrar(e.id, 'RESPONSAVEL_ALTERADO', 'empresa', e.id, ator, { de, para });
      }
      return json(res, e);
    }
    if (resto === '/historico') return json(res, [...(historico[e.id] ?? [])].reverse());
    const c = resto.match(/^\/contatos\/?(.*)$/);
    if (c) return rotasDeContatos(req, res, e.id, c[1], corpo, ator);
  }
  return problema(res, 404, `Rota não simulada: ${req.method} ${p}`);
}

async function atender(req, res, face) {
  if (await rotasDeSessao(req, res, face, empresas)) return;
  if (!req.url.startsWith('/api/')) return problema(res, 404, `Rota não simulada: ${req.method} ${req.url}`);
  // Página pública de captura (Smart Cloud /conhecer): sem login, como no BFF com BFF_CAPTURA_PUBLICA=true.
  if (req.method === 'POST' && req.url.split('?')[0] === '/api/v1/publico/leads') {
    const r = receberCaptura(await lerCorpo(req));
    if (r.status !== 202) return problema(res, r.status, r.detail);
    if (r.alerta) alertar(...r.alerta);
    return json(res, { mensagem: 'Recebemos seus dados. Vamos falar com você pelo WhatsApp.' }, 202);
  }
  const ator = atorDaRequisicao(req, face);
  // Como o BFF: API sem sessão responde 401, e o SPA leva ao login (/oauth2/authorization/performa).
  if (!ator) return problema(res, 401, 'Sessão expirada ou inexistente.');
  return api(req, res, ator);
}

function subir(porta, face, nome) {
  createServer((req, res) =>
    setTimeout(() => atender(req, res, face).catch((erro) => problema(res, 500, String(erro))), ATRASO_MS),
  )
    .on('error', (erro) => {
      // As duas faces sobem a mesma API; se já está no ar (outro terminal), segue com a que existe.
      if (erro.code === 'EADDRINUSE') console.log(`API simulada (${nome}) já está no ar na porta ${porta}.`);
      else throw erro;
    })
    .listen(porta, () => console.log(`API simulada (${nome}) em http://localhost:${porta}`));
}

subir(PORTA_TIME, 'time', 'Service Manager, usuários do time');
subir(PORTA_CLIENTE, 'cliente', 'Smart Cloud, usuários de cliente');
