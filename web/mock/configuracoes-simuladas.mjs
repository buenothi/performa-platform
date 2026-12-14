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

// Também são as pessoas que aparecem no login simulado do Service Manager (sessoes-simuladas.mjs).
export const usuarios = [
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

let regras = { validadeConviteHoras: 72, dominiosLiberados: ['performacloud.com.br'], atualizadoEm: null };

let versaoServico = 0;
const servico = (codigo, nome, descricao, cobranca, valorMensal, valorImplantacao, ativo = true) => ({
  id: randomUUID(), codigo, nome, descricao, cobranca, valorMensal, valorImplantacao, ativo, ordem: versaoServico++,
  atualizadoEm: diasAtras(3), versao: 0,
});
const servicos = [
  servico('stack_n8n_ia', 'Automação n8n com IA', 'Stack n8n com agente de IA, hospedada e monitorada', 'MENSAL', 890, 2500),
  servico('whatsapp_oficial', 'Atendimento WhatsApp oficial', 'Número na API oficial da Meta com Chatwoot', 'MENSAL', 390, 800),
  servico('whatsapp_evolution', 'Atendimento WhatsApp (Evolution)', 'Para estruturas enxutas', 'MENSAL', 190, 400),
  servico('pabx_asterisk', 'PABX em nuvem (Asterisk)', 'Ramal por usuário', 'POR_USUARIO', 39.9, 0),
  servico('m365_suporte', 'Suporte Microsoft 365', null, 'POR_USUARIO', 25, 0, false),
];

const campo = (nome, rotulo, segredo, obrigatorio, dica = null) => ({ nome, rotulo, segredo, obrigatorio, dica, valor: null, preenchido: false, finalDoValor: null });
const integracoes = [
  { tipo: 'ASAAS', nome: 'Asaas', descricao: 'Cobrança, boletos, Pix e NFS-e', ativa: true, ambiente: 'SANDBOX', ambientes: ['SANDBOX', 'PRODUCAO'],
    campos: [{ ...campo('api_key', 'Chave de API', true, true, 'Em Asaas > Integrações > Chave de API'), preenchido: true, finalDoValor: '9f3a' },
      campo('token_webhook', 'Token do webhook', true, false, 'O mesmo token informado ao criar o webhook no Asaas')],
    configurada: true, atualizadoEm: diasAtras(1), versao: 0 },
  { tipo: 'CLICKSIGN', nome: 'Clicksign', descricao: 'Assinatura eletrônica dos contratos', ativa: false, ambiente: 'SANDBOX', ambientes: ['SANDBOX', 'PRODUCAO'],
    campos: [campo('access_token', 'Access token', true, true, 'Em Clicksign > Configurações > API')], configurada: false, atualizadoEm: null, versao: 0 },
  { tipo: 'WHATSAPP_OFICIAL', nome: 'WhatsApp oficial (Meta)', descricao: 'API oficial do WhatsApp Business (Cloud API)', ativa: false, ambiente: 'PRODUCAO', ambientes: ['PRODUCAO'],
    campos: [campo('phone_number_id', 'ID do número de telefone', false, true, 'No painel da Meta, em WhatsApp > Configuração da API'),
      campo('waba_id', 'ID da conta do WhatsApp Business', false, true), campo('access_token', 'Token de acesso permanente', true, true, 'Token de um usuário do sistema da Meta'),
      campo('app_secret', 'Chave secreta do app', true, false, 'Valida a assinatura dos webhooks'), campo('verify_token', 'Token de verificação do webhook', true, false),
      campo('modelo_alerta', 'Modelo de mensagem dos alertas', false, false, 'Nome de um modelo da categoria Utilidade aprovado na Meta, com duas variáveis: {{1}} título e {{2}} texto'),
      campo('idioma_modelo', 'Idioma do modelo', false, false, 'Padrão: pt_BR')],
    configurada: false, atualizadoEm: null, versao: 0 },
  { tipo: 'EVOLUTION', nome: 'Evolution API', descricao: 'WhatsApp não oficial, para estruturas enxutas', ativa: false, ambiente: 'PRODUCAO', ambientes: ['PRODUCAO'],
    campos: [campo('url_base', 'Endereço da Evolution API', false, true, 'Ex.: https://evolution.seudominio.com.br'), campo('instancia_padrao', 'Instância padrão', false, false),
      campo('api_key', 'API key global', true, true, 'AUTHENTICATION_API_KEY do servidor da Evolution')],
    configurada: false, atualizadoEm: null, versao: 0 },
  { tipo: 'GOOGLE_AGENDA', nome: 'Google Agenda', descricao: 'Cada pessoa do time conecta a própria agenda do Google (OAuth)', ativa: true, ambiente: 'PRODUCAO', ambientes: ['PRODUCAO'],
    campos: [{ ...campo('client_id', 'ID do cliente OAuth', false, true, 'Google Cloud > APIs e serviços > Credenciais. Endereço de retorno: <Service Manager>/api/v1/agenda/retorno/google'),
      valor: '123456789-exemplo.apps.googleusercontent.com', preenchido: true },
      { ...campo('client_secret', 'Chave secreta do cliente', true, true), preenchido: true, finalDoValor: 'x7Qe' }],
    configurada: true, atualizadoEm: diasAtras(1), versao: 0 },
  { tipo: 'MICROSOFT_AGENDA', nome: 'Outlook (Microsoft)', descricao: 'Cada pessoa do time conecta a agenda do Outlook.com ou do Microsoft 365 (OAuth)', ativa: false, ambiente: 'PRODUCAO', ambientes: ['PRODUCAO'],
    campos: [campo('client_id', 'ID do aplicativo (cliente)', false, true, 'Entra > Registros de aplicativo. Endereço de retorno: <Service Manager>/api/v1/agenda/retorno/microsoft'),
      campo('client_secret', 'Segredo do cliente', true, true, 'Em Certificados e segredos. Anote quando vence'),
      campo('tenant', 'Locatário', false, false, 'Vazio = common (contas pessoais e de qualquer empresa). Use o ID do locatário para aceitar só o seu M365')],
    configurada: false, atualizadoEm: null, versao: 0 },
  // Central de telefonia do softphone. Para testar com uma central de verdade (ex.: um Asterisk com WebRTC), suba a
  // API simulada com MOCK_PABX_WSS=wss://... MOCK_PABX_DOMINIO=... MOCK_RAMAL_SENHA=... (ramal 2001 do Thiago).
  { tipo: 'PABX', nome: 'Telefonia (PABX em nuvem)', descricao: 'Central que o softphone do Service Manager usa para ligar e atender',
    ativa: !!process.env.MOCK_PABX_WSS, ambiente: 'PRODUCAO', ambientes: ['PRODUCAO'],
    campos: [{ ...campo('servidor_wss', 'Endereço WebSocket seguro (WSS) da central', false, true,
        'Ex.: wss://pabx.seudominio.com.br:8089/ws. A central precisa aceitar ramais WebRTC'), valor: process.env.MOCK_PABX_WSS ?? null, preenchido: !!process.env.MOCK_PABX_WSS },
      { ...campo('dominio_sip', 'Domínio SIP', false, true, 'Domínio ou IP em que os ramais se registram (ex.: pabx.seudominio.com.br)'),
        valor: process.env.MOCK_PABX_DOMINIO ?? null, preenchido: !!process.env.MOCK_PABX_DOMINIO },
      campo('prefixo_externo', 'Prefixo para ligação externa', false, false, 'Dígitos que a central pede antes de um número de fora (ex.: 0). Usado no Ligar dos contatos'),
      campo('servidores_ice', 'Servidores STUN/TURN', false, false, 'Separados por vírgula. Ex.: stun:stun.l.google.com:19302, turn:turn.seudominio.com.br:3478'),
      campo('turn_usuario', 'Usuário do TURN', false, false), campo('turn_senha', 'Senha do TURN', true, false)],
    configurada: !!process.env.MOCK_PABX_WSS, atualizadoEm: process.env.MOCK_PABX_WSS ? diasAtras(1) : null, versao: 0 },
  // Destinos de arquivos: o S3 já vem ligado (um MinIO de exemplo) para dar para testar a troca e a migração.
  { tipo: 'ARMAZENAMENTO_S3', nome: 'S3 / MinIO', descricao: 'Contratos e anexos num bucket S3 ou compatível (MinIO, Cloudflare R2, Wasabi)',
    ativa: true, ambiente: 'PRODUCAO', ambientes: ['PRODUCAO'],
    campos: [{ ...campo('url_endpoint', 'Endereço do serviço', false, false, 'Vazio para o S3 da AWS. MinIO, R2 etc.: ex. https://minio.seudominio.com.br'),
      valor: 'https://minio.performacloud.com.br', preenchido: true },
    { ...campo('regiao', 'Região', false, true, 'Ex.: us-east-1 ou sa-east-1. No MinIO, us-east-1'), valor: 'us-east-1', preenchido: true },
    { ...campo('bucket', 'Bucket', false, true, 'Crie o bucket antes, privado e com versionamento ligado'), valor: 'performa-contratos', preenchido: true },
    campo('prefixo', 'Prefixo das chaves', false, false, 'Ex.: producao. Vazio grava na raiz do bucket'),
    { ...campo('access_key_id', 'Access key ID', true, true, 'Chave de um usuário só com acesso a este bucket'), preenchido: true, finalDoValor: 'K7QX' },
    { ...campo('secret_access_key', 'Secret access key', true, true), preenchido: true, finalDoValor: 'a91f' }],
    configurada: true, atualizadoEm: diasAtras(0), versao: 0 },
  { tipo: 'GOOGLE_DRIVE', nome: 'Google Drive', descricao: 'Contratos e anexos numa pasta do Google Drive, organizados por empresa',
    ativa: false, ambiente: 'PRODUCAO', ambientes: ['PRODUCAO'],
    campos: [campo('pasta_id', 'ID da pasta', false, true, 'O final do endereço da pasta: drive.google.com/drive/folders/<ID>'),
      campo('client_id', 'Client ID (OAuth)', false, true, 'Google Cloud > APIs e serviços > Credenciais'),
      campo('client_secret', 'Client secret', true, true),
      campo('refresh_token', 'Refresh token', true, true, 'Com o escopo https://www.googleapis.com/auth/drive (passo a passo em docs/arquivos.md)')],
    configurada: false, atualizadoEm: null, versao: 0 },
  { tipo: 'DROPBOX', nome: 'Dropbox', descricao: 'Contratos e anexos numa pasta do Dropbox, organizados por empresa',
    ativa: false, ambiente: 'PRODUCAO', ambientes: ['PRODUCAO'],
    campos: [campo('pasta', 'Pasta', false, false, 'Ex.: /Performa. Vazio grava na raiz da pasta do app'),
      campo('app_key', 'App key', false, true, 'Em dropbox.com/developers/apps > seu app'),
      campo('app_secret', 'App secret', true, true),
      campo('refresh_token', 'Refresh token', true, true, 'Gerado com token_access_type=offline (passo a passo em docs/arquivos.md)')],
    configurada: false, atualizadoEm: null, versao: 0 },
  { tipo: 'SLACK', nome: 'Slack', descricao: 'Alertas e lembretes do time num canal do Slack', ativa: true, ambiente: 'PRODUCAO', ambientes: ['PRODUCAO'],
    campos: [{ ...campo('webhook_url', 'URL do webhook de entrada', true, true,
      'No Slack: crie um app, ative Incoming Webhooks e adicione um webhook ao canal (https://hooks.slack.com/...)'), preenchido: true, finalDoValor: 'Xk2q' }],
    configurada: true, atualizadoEm: diasAtras(2), versao: 0 },
  { tipo: 'TEAMS', nome: 'Microsoft Teams', descricao: 'Alertas e lembretes do time num canal do Teams (precisa do Microsoft 365)', ativa: false, ambiente: 'PRODUCAO',
    ambientes: ['PRODUCAO'], campos: [campo('webhook_url', 'URL do webhook do fluxo', true, true,
      'No Teams: Workflows > "Enviar alertas de webhook para um canal" e copie a URL gerada')],
    configurada: false, atualizadoEm: null, versao: 0 },
];

/** A Agenda simulada lê daqui se o administrador ligou o Google ou o Outlook. */
export const integracaoLigada = (tipo) => integracoes.some((i) => i.tipo === tipo && i.ativa);
/** Usado pelos alertas simulados: o canal está ligado em Integrações? */
export const integracaoAtiva = (tipo) => integracoes.find((i) => i.tipo === tipo)?.ativa ?? false;

// Configurações > Armazenamento: destino dos arquivos novos e migração (simulada, um arquivo a cada 400 ms).
const DESTINOS = [
  { destino: 'BANCO', nome: 'Banco de dados', integracao: null },
  { destino: 'S3', nome: 'S3 / MinIO', integracao: 'ARMAZENAMENTO_S3' },
  { destino: 'GOOGLE_DRIVE', nome: 'Google Drive', integracao: 'GOOGLE_DRIVE' },
  { destino: 'DROPBOX', nome: 'Dropbox', integracao: 'DROPBOX' },
];
const armazenamento = { destino: 'BANCO', versao: 0, atualizadoEm: null, atualizadoPor: null,
  arquivos: { BANCO: 6, S3: 0, GOOGLE_DRIVE: 0, DROPBOX: 0 },
  migracao: { emAndamento: false, destino: null, total: 0, movidos: 0, falhas: 0, ultimaFalha: null, iniciadaEm: null, terminadaEm: null, iniciadaPor: null } };
const disponivel = (d) => !d.integracao || !!integracoes.find((i) => i.tipo === d.integracao)?.ativa;
const nomeDestino = (destino) => DESTINOS.find((d) => d.destino === destino).nome;
const respostaArmazenamento = () => ({
  destino: armazenamento.destino, versao: armazenamento.versao, atualizadoEm: armazenamento.atualizadoEm, atualizadoPor: armazenamento.atualizadoPor,
  destinos: DESTINOS.map((d) => ({ ...d, disponivel: disponivel(d), arquivos: armazenamento.arquivos[d.destino] })),
  foraDoDestino: Object.entries(armazenamento.arquivos).filter(([d]) => d !== armazenamento.destino).reduce((s, [, n]) => s + n, 0),
  migracao: { ...armazenamento.migracao },
});
/** Simula o teste de conexão: integração desligada ou bucket "erro" falham com a mensagem que a Core API daria. */
function testarDestino(destino) {
  const d = DESTINOS.find((x) => x.destino === destino);
  if (!d) return 'Destino desconhecido';
  if (!disponivel(d)) return `A integração ${d.nome} está desligada ou sem credenciais. Ligue em Configurações > Integrações.`;
  const bucket = integracoes.find((i) => i.tipo === 'ARMAZENAMENTO_S3').campos.find((c) => c.nome === 'bucket').valor;
  if (destino === 'S3' && bucket === 'erro') return 'S3 / MinIO: o bucket não existe';
  return null;
}

function rotasDeArmazenamento({ req, res, corpo, ator, p, json, problema }) {
  const base = '/api/v1/configuracoes/armazenamento';
  if (p === base && req.method === 'GET') return json(res, respostaArmazenamento(), 200, { etag: `"${armazenamento.versao}"` }), true;
  if (p === base && req.method === 'PUT') {
    if (req.headers['if-match'] !== `"${armazenamento.versao}"`) return problema(res, 412, 'Outra pessoa mudou o armazenamento enquanto você editava. Recarregue e tente de novo.'), true;
    if (armazenamento.migracao.emAndamento) return problema(res, 409, 'Espere a migração em andamento terminar para trocar o destino'), true;
    const falha = corpo.destino === 'BANCO' ? null : testarDestino(corpo.destino);
    if (falha) return problema(res, 422, falha), true;
    Object.assign(armazenamento, { destino: corpo.destino, versao: armazenamento.atualizadoEm ? armazenamento.versao + 1 : 0,
      atualizadoEm: agora(), atualizadoPor: ator.usuarioId });
    return json(res, respostaArmazenamento(), 200, { etag: `"${armazenamento.versao}"` }), true;
  }
  if (p === `${base}/testar` && req.method === 'POST') {
    const falha = testarDestino(corpo.destino);
    return falha ? problema(res, 422, falha) : (res.writeHead(204), res.end()), true;
  }
  if (p === `${base}/migracao` && req.method === 'POST') {
    if (armazenamento.migracao.emAndamento) return problema(res, 409, 'Já há uma migração em andamento'), true;
    const alvo = armazenamento.destino;
    const total = respostaArmazenamento().foraDoDestino;
    armazenamento.migracao = { emAndamento: true, destino: alvo, total, movidos: 0, falhas: 0, ultimaFalha: null,
      iniciadaEm: agora(), terminadaEm: null, iniciadaPor: ator.usuarioId };
    const passo = setInterval(() => {
      const origem = Object.keys(armazenamento.arquivos).find((d) => d !== alvo && armazenamento.arquivos[d] > 0);
      if (!origem) {
        clearInterval(passo);
        Object.assign(armazenamento.migracao, { emAndamento: false, terminadaEm: agora() });
        return;
      }
      armazenamento.arquivos[origem]--;
      armazenamento.arquivos[alvo]++;
      armazenamento.migracao.movidos++;
    }, 400);
    return json(res, armazenamento.migracao, 202), true;
  }
  return false;
}

// Ramais do time (módulo Telefonia). Senha fica só aqui no servidor simulado, como no real (cifrada).
const ramais = [
  { usuarioId: 'u-time', numero: '2001', usuarioSip: '2001', nomeExibicao: null, ativo: true, temSenha: true, atualizadoEm: diasAtras(1), versao: 0 },
];
const senhasDosRamais = new Map([['u-time', process.env.MOCK_RAMAL_SENHA ?? 'senha-simulada']]);
const valorDe = (i, nome) => i.campos.find((c) => c.nome === nome)?.valor ?? null;

function rotasDeTelefonia({ req, res, corpo, ator, p, json, problema }) {
  let m;
  if (p === '/api/v1/telefonia/ramais' && req.method === 'GET') {
    const pabx = integracoes.find((i) => i.tipo === 'PABX');
    return json(res, { centralLigada: pabx.ativa, cofreDisponivel: true, ramais }), true;
  }
  if ((m = p.match(/^\/api\/v1\/telefonia\/ramais\/([^/]+)$/))) {
    const id = decodeURIComponent(m[1]);
    const atual = ramais.find((r) => r.usuarioId === id);
    if (req.method === 'DELETE') {
      if (!atual) return problema(res, 404, 'Esta pessoa ainda não tem ramal'), true;
      ramais.splice(ramais.indexOf(atual), 1);
      senhasDosRamais.delete(id);
      res.writeHead(204).end();
      return true;
    }
    if (req.method === 'PUT') {
      const numero = String(corpo.numero ?? '').trim();
      if (!/^\d{2,10}$/.test(numero)) return problema(res, 400, 'Ramal inválido: use de 2 a 10 dígitos (ex.: 2001)'), true;
      if (ramais.some((r) => r.numero === numero && r.usuarioId !== id)) return problema(res, 409, `O ramal ${numero} já é de outra pessoa do time`), true;
      if (corpo.senha) senhasDosRamais.set(id, corpo.senha);
      if (corpo.ativo && !senhasDosRamais.has(id)) return problema(res, 400, 'Informe a senha do ramal para ativá-lo'), true;
      const r = { usuarioId: id, numero, usuarioSip: corpo.usuarioSip?.trim() || numero, nomeExibicao: corpo.nomeExibicao?.trim() || null,
        ativo: !!corpo.ativo, temSenha: senhasDosRamais.has(id), atualizadoEm: agora(), versao: atual ? atual.versao + 1 : 0 };
      if (atual) ramais.splice(ramais.indexOf(atual), 1, r); else ramais.push(r);
      return json(res, r), true;
    }
  }
  if (p === '/api/v1/telefonia/minha-linha' && req.method === 'GET') {
    const pabx = integracoes.find((i) => i.tipo === 'PABX');
    if (!pabx.ativa) return problema(res, 409, 'A telefonia ainda não foi ligada em Configurações > Telefonia'), true;
    const r = ramais.find((x) => x.usuarioId === ator.usuarioId && x.ativo);
    if (!r) return problema(res, 409, 'Você ainda não tem um ramal ativo. Peça ao administrador'), true;
    const ice = (valorDe(pabx, 'servidores_ice') ?? '').split(/[,;\s]+/).filter(Boolean)
      .map((urls) => ({ urls, username: urls.startsWith('turn') ? valorDe(pabx, 'turn_usuario') : null, credential: null }));
    return json(res, { servidorWss: valorDe(pabx, 'servidor_wss'), dominioSip: valorDe(pabx, 'dominio_sip'),
      prefixoExterno: valorDe(pabx, 'prefixo_externo'), servidoresIce: ice, ramal: r.numero, usuarioSip: r.usuarioSip,
      nomeExibicao: r.nomeExibicao, senha: senhasDosRamais.get(r.usuarioId) }), true;
  }
  return false;
}

/** Arquivo novo (PDF de contrato enviado para aceite) conta no destino atual. */
export function arquivoGuardado() {
  armazenamento.arquivos[armazenamento.destino]++;
}

function rotasExtras({ req, res, corpo, ator, p, json, problema }) {
  let m;
  if (rotasDeArmazenamento({ req, res, corpo, ator, p, json, problema })) return true;
  if (p === '/api/v1/usuarios/regras-de-acesso') {
    if (req.method === 'GET') return json(res, regras), true;
    const h = corpo.validadeConviteHoras;
    if (!(h >= 1 && h <= 720)) return problema(res, 400, 'A validade do convite vai de 1 a 720 horas (30 dias)'), true;
    regras = { validadeConviteHoras: h, dominiosLiberados: [...new Set(corpo.dominiosLiberados)], atualizadoEm: agora() };
    return json(res, regras), true;
  }
  if (p === '/api/v1/catalogo/servicos' && req.method === 'GET') {
    const ativos = new URL(req.url, 'http://x').searchParams.get('ativos') === 'true';
    return json(res, servicos.filter((s) => !ativos || s.ativo).sort((a, b) => b.ativo - a.ativo || a.ordem - b.ordem)), true;
  }
  if (p === '/api/v1/catalogo/servicos' && req.method === 'POST') {
    if (servicos.some((s) => s.codigo === corpo.codigo)) return problema(res, 409, `Já existe um serviço com o código ${corpo.codigo}`), true;
    const s = { ...corpo, id: randomUUID(), atualizadoEm: agora(), versao: 0 };
    servicos.push(s);
    return json(res, s, 201), true;
  }
  if ((m = p.match(/^\/api\/v1\/catalogo\/servicos\/([^/]+)$/)) && req.method === 'PUT') {
    const s = servicos.find((x) => x.id === m[1]);
    if (!s) return problema(res, 404, 'Serviço não encontrado'), true;
    Object.assign(s, corpo, { atualizadoEm: agora(), versao: s.versao + 1 });
    return json(res, s), true;
  }
  if (p === '/api/v1/configuracoes/integracoes' && req.method === 'GET') return json(res, { cofreDisponivel: true, integracoes }), true;
  if ((m = p.match(/^\/api\/v1\/configuracoes\/integracoes\/([A-Z_]+)$/)) && req.method === 'PUT') {
    const i = integracoes.find((x) => x.tipo === m[1]);
    if (!i) return problema(res, 404, 'Integração desconhecida'), true;
    for (const c of i.campos) {
      if (c.segredo && corpo.segredos?.[c.nome] !== undefined) {
        const v = corpo.segredos[c.nome];
        Object.assign(c, v ? { preenchido: true, finalDoValor: v.length > 8 ? v.slice(-4) : null } : { preenchido: false, finalDoValor: null });
      }
      if (!c.segredo) Object.assign(c, { valor: corpo.parametros?.[c.nome] || null, preenchido: !!corpo.parametros?.[c.nome] });
    }
    if (corpo.ativa) {
      const falta = i.campos.find((c) => c.obrigatorio && !c.preenchido);
      if (falta) return problema(res, 400, `Para ativar, preencha: ${falta.rotulo}`), true;
    }
    Object.assign(i, { ativa: corpo.ativa, ambiente: corpo.ambiente, configurada: true, atualizadoEm: agora(), versao: i.versao + 1 });
    return json(res, i), true;
  }
  return false;
}

/** Quem já criou a senha (no Auth Server, é ter senha_hash). */
export const comSenha = new Set(usuarios.filter((u) => u.situacao !== 'CONVITE_PENDENTE').map((u) => u.id));

/** Convites em aberto: token → { usuarioId, expiraEm }. O link abre no próprio ng serve (/convite/...), que manda para a API simulada. */
export const convites = new Map();
const convite = (req, u) => {
  for (const [t, c] of convites) if (c.usuarioId === u.id) convites.delete(t); // link novo invalida o anterior
  const token = randomUUID().replaceAll('-', '');
  const expiraEm = emHoras(regras.validadeConviteHoras);
  convites.set(token, { usuarioId: u.id, expiraEm });
  return { url: `http://${req.headers.host ?? 'localhost:4200'}/convite/${token}`, expiraEm };
};

/** Devolve true se tratou a rota. */
export function rotasDeConfiguracoes({ req, res, corpo, ator, url, json, problema }) {
  const p = url.pathname;
  if (!['/api/v1/usuarios', '/api/v1/configuracoes', '/api/v1/catalogo', '/api/v1/telefonia'].some((x) => p.startsWith(x))) return false;
  if (ator.tenantType !== 'OPERADOR') return problema(res, 403, 'Só o time Performa.'), true;
  if (rotasExtras({ req, res, corpo, ator, p, json, problema })) return true;
  if (rotasDeTelefonia({ req, res, corpo, ator, p, json, problema })) return true;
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
    if (regras.dominiosLiberados.length && !regras.dominiosLiberados.includes(email.split('@')[1])) {
      return problema(res, 400, `O e-mail precisa ser de um domínio liberado em Configurações > Acesso: ${regras.dominiosLiberados.join(', ')}`), true;
    }
    if (usuarios.some((u) => u.email === email)) return problema(res, 409, `Já existe um usuário com o e-mail ${email}`), true;
    const u = { id: randomUUID(), nome: corpo.nome, email, papeis: ordem(corpo.papeis), situacao: 'CONVITE_PENDENTE',
      ultimoAcessoEm: null, criadoEm: agora(), conviteExpiraEm: null };
    const c = convite(req, u);
    u.conviteExpiraEm = c.expiraEm;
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
      for (const [t, c] of convites) if (c.usuarioId === u.id) convites.delete(t);
      return json(res, u), true;
    }
    if (acao === '/acoes/reativar') {
      // Como no Auth Server: quem nunca entrou (nunca criou a senha) volta como convite pendente.
      u.situacao = comSenha.has(u.id) ? 'ATIVO' : 'CONVITE_PENDENTE';
      return json(res, u), true;
    }
    if (acao === '/acoes/gerar-convite') {
      if (u.situacao === 'DESATIVADO') return problema(res, 400, 'Reative o usuário antes de gerar um link de acesso'), true;
      const c = convite(req, u);
      if (u.situacao === 'CONVITE_PENDENTE') u.conviteExpiraEm = c.expiraEm;
      return json(res, { usuario: u, convite: c }), true;
    }
  }
  return problema(res, 404, `Rota não simulada: ${req.method} ${p}`), true;
}
