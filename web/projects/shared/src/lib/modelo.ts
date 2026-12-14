/** Tipos da API do Core (espelham docs/api/openapi.yaml) e os rótulos em português de cada enum. */

export type TipoPessoa = 'PJ' | 'PF';
export type Segmento = 'ADVOCACIA' | 'CLINICA' | 'CORRETORA' | 'OUTRO';
export type Porte = 'MEI' | 'ME' | 'EPP' | 'MEDIO' | 'GRANDE';
export type Origem = 'INDICACAO' | 'CONTADOR_PARCEIRO' | 'SITE' | 'REDES_SOCIAIS' | 'PROSPECCAO' | 'OUTRO';
export type Estagio = 'LEAD' | 'DIAGNOSTICO' | 'PROPOSTA' | 'ONBOARDING' | 'ATIVO' | 'SUSPENSO' | 'ENCERRADO';
export type TipoEndereco = 'SEDE' | 'COBRANCA' | 'ENTREGA';
export type PapelContato = 'FOCAL' | 'FINANCEIRO' | 'TECNICO' | 'SIGNATARIO' | 'DECISOR';

export interface Endereco {
  tipo: TipoEndereco;
  cep: string;
  logradouro: string;
  numero: string;
  complemento: string | null;
  bairro: string | null;
  municipio: string;
  codigoIbge: string | null;
  uf: string;
}

export interface DadosCadastrais {
  razaoSocial: string;
  nomeFantasia: string | null;
  inscricaoEstadual: string | null;
  inscricaoMunicipal: string | null;
  segmento: Segmento | null;
  porte: Porte | null;
  qtdUsuarios: number | null;
  origem: Origem | null;
  enderecos: Endereco[];
}

export interface Empresa extends DadosCadastrais {
  id: string;
  tipoPessoa: TipoPessoa;
  documento: string;
  estagio: Estagio;
  /** Pessoa do time que cuida da empresa (id do usuário); null quando ninguém. O cliente sempre recebe null. */
  responsavelId?: string | null;
  criadoEm: string;
  atualizadoEm: string;
  versao: number;
}

export interface NovaEmpresa extends DadosCadastrais {
  documento: string;
}

export interface DadosContato {
  nome: string;
  cpf: string | null;
  email: string | null;
  telefone: string | null;
  whatsapp: string | null;
  cargo: string | null;
  papeis: PapelContato[];
  consentimentoComunicacao: boolean;
}

export interface Contato {
  id: string;
  empresaId: string;
  nome: string;
  cpf: string | null;
  email: string | null;
  telefone: string | null;
  whatsapp: string | null;
  cargo: string | null;
  papeis: PapelContato[];
  usuario: boolean;
  consentimentoComunicacaoEm: string | null;
  criadoEm: string;
  atualizadoEm: string;
  versao: number;
}

export interface DadosCep {
  cep: string;
  logradouro: string | null;
  numero: string | null;
  complemento: string | null;
  bairro: string | null;
  municipio: string | null;
  codigoIbge: string | null;
  uf: string | null;
}

export interface DadosCnpj {
  cnpj: string;
  razaoSocial: string | null;
  nomeFantasia: string | null;
  porte: Porte | null;
  situacaoCadastral: string | null;
  endereco: DadosCep;
  /** Provedor que respondeu (BrasilAPI, CNPJá, ReceitaWS). */
  fonte?: string | null;
}

export type AcaoHistorico =
  | 'EMPRESA_CRIADA'
  | 'EMPRESA_ATUALIZADA'
  | 'ESTAGIO_ALTERADO'
  | 'RESPONSAVEL_ALTERADO'
  | 'CONTATO_CRIADO'
  | 'CONTATO_ATUALIZADO'
  | 'CONTATO_REMOVIDO'
  | 'CONTRATO_CRIADO'
  | 'CONTRATO_RASCUNHO'
  | 'CONTRATO_AGUARDANDO_ASSINATURA'
  | 'CONTRATO_ASSINADO'
  | 'CONTRATO_ATIVO'
  | 'CONTRATO_CANCELADO';

export interface EventoHistorico {
  acao: AcaoHistorico;
  recurso: 'empresa' | 'contato' | 'contrato';
  recursoId: string | null;
  atorId: string | null;
  atorTipo: 'OPERADOR' | 'CLIENTE' | null;
  detalhes: Record<string, unknown>;
  em: string;
}

export const SEGMENTOS: Record<Segmento, string> = {
  ADVOCACIA: 'Advocacia',
  CLINICA: 'Clínica',
  CORRETORA: 'Corretora',
  OUTRO: 'Outro',
};

export const PORTES: Record<Porte, string> = {
  MEI: 'MEI',
  ME: 'Microempresa (ME)',
  EPP: 'Pequeno porte (EPP)',
  MEDIO: 'Médio porte',
  GRANDE: 'Grande porte',
};

export const ORIGENS: Record<Origem, string> = {
  INDICACAO: 'Indicação',
  CONTADOR_PARCEIRO: 'Contador parceiro',
  SITE: 'Site',
  REDES_SOCIAIS: 'Redes sociais',
  PROSPECCAO: 'Prospecção ativa',
  OUTRO: 'Outro',
};

export const ESTAGIOS: Record<Estagio, string> = {
  LEAD: 'Lead',
  DIAGNOSTICO: 'Diagnóstico',
  PROPOSTA: 'Proposta',
  ONBOARDING: 'Onboarding',
  ATIVO: 'Ativo',
  SUSPENSO: 'Suspenso',
  ENCERRADO: 'Encerrado',
};

/** Estágios da linha do ciclo de vida. SUSPENSO e ENCERRADO ficam fora da linha, como desvios. */
export const CICLO_DE_VIDA: Estagio[] = ['LEAD', 'DIAGNOSTICO', 'PROPOSTA', 'ONBOARDING', 'ATIVO'];

export const PAPEIS: Record<PapelContato, string> = {
  FOCAL: 'Ponto focal',
  FINANCEIRO: 'Financeiro',
  TECNICO: 'Técnico',
  SIGNATARIO: 'Signatário',
  DECISOR: 'Decisor',
};

export const UFS = [
  'AC', 'AL', 'AM', 'AP', 'BA', 'CE', 'DF', 'ES', 'GO', 'MA', 'MG', 'MS', 'MT', 'PA', 'PB', 'PE', 'PI', 'PR',
  'RJ', 'RN', 'RO', 'RR', 'RS', 'SC', 'SE', 'SP', 'TO',
];

/** Lista [valor, rótulo] para selects. */
export function opcoes<T extends string>(rotulos: Record<T, string>): [T, string][] {
  return Object.entries(rotulos) as [T, string][];
}
