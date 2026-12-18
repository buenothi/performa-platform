import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

// ------------------------------------------------------------------ plano de contas

export type GrupoContabil = 'ATIVO' | 'PASSIVO' | 'PATRIMONIO_LIQUIDO' | 'RECEITA' | 'DESPESA';
export type TipoDeConta = 'SINTETICA' | 'ANALITICA';
export type Natureza = 'DEVEDORA' | 'CREDORA';
export type ClasseDre =
  | 'RECEITA_BRUTA'
  | 'DEDUCAO'
  | 'CUSTO'
  | 'DESPESA_OPERACIONAL'
  | 'OUTRAS_RECEITAS'
  | 'OUTRAS_DESPESAS'
  | 'RECEITA_FINANCEIRA'
  | 'DESPESA_FINANCEIRA'
  | 'TRIBUTOS_SOBRE_LUCRO';
export type AtividadeDoFluxo = 'OPERACIONAL' | 'INVESTIMENTO' | 'FINANCIAMENTO';

export interface Conta {
  id: string;
  codigo: string;
  nome: string;
  grupo: GrupoContabil;
  tipo: TipoDeConta;
  natureza: Natureza;
  contaPaiId: string | null;
  nivel: number;
  /** Papel na automação (CLIENTES, RECEITA_MENSALIDADE, BANCO_COBRANCA...). */
  papel: string | null;
  disponibilidade: boolean;
  classeDre: ClasseDre | null;
  atividadeFluxo: AtividadeDoFluxo | null;
  classeDreEfetiva: ClasseDre | null;
  atividadeFluxoEfetiva: AtividadeDoFluxo;
  descricao: string | null;
  ativa: boolean;
  /** Só quando pedido com saldos: saldo na natureza da conta. */
  saldo: number | null;
  versao: number;
}

export interface DadosConta {
  contaPaiId?: string;
  codigo?: string;
  tipo?: TipoDeConta;
  nome: string;
  natureza?: Natureza | null;
  disponibilidade: boolean;
  classeDre: ClasseDre | null;
  atividadeFluxo: AtividadeDoFluxo | null;
  descricao: string | null;
  ativa?: boolean;
}

export const GRUPOS: Record<GrupoContabil, string> = {
  ATIVO: 'Ativo',
  PASSIVO: 'Passivo',
  PATRIMONIO_LIQUIDO: 'Patrimônio líquido',
  RECEITA: 'Receitas',
  DESPESA: 'Custos e despesas',
};

export const CLASSES_DRE: Record<ClasseDre, string> = {
  RECEITA_BRUTA: 'Receita operacional bruta',
  DEDUCAO: 'Deduções da receita bruta',
  CUSTO: 'Custos dos serviços prestados',
  DESPESA_OPERACIONAL: 'Despesas operacionais',
  OUTRAS_RECEITAS: 'Outras receitas',
  OUTRAS_DESPESAS: 'Outras despesas',
  RECEITA_FINANCEIRA: 'Receitas financeiras',
  DESPESA_FINANCEIRA: 'Despesas financeiras',
  TRIBUTOS_SOBRE_LUCRO: 'IRPJ e CSLL',
};

export const ATIVIDADES: Record<AtividadeDoFluxo, string> = {
  OPERACIONAL: 'Operacional',
  INVESTIMENTO: 'Investimento',
  FINANCIAMENTO: 'Financiamento',
};

export const PAPEIS_DA_CONTA: Record<string, string> = {
  CAIXA: 'Caixa',
  BANCO_PADRAO: 'Banco dos pagamentos e recebimentos à mão',
  BANCO_COBRANCA: 'Banco que recebe as cobranças (Asaas)',
  CLIENTES: 'Clientes a receber',
  FORNECEDORES: 'Fornecedores a pagar',
  LUCROS_ACUMULADOS: 'Lucros acumulados',
  RECEITA_MENSALIDADE: 'Receita das mensalidades',
  RECEITA_IMPLANTACAO: 'Receita das implantações',
  RECEITA_AVULSA: 'Receita das cobranças avulsas',
  DESCONTOS: 'Descontos concedidos',
  JUROS_RECEBIDOS: 'Juros e multas recebidos',
  TARIFAS: 'Tarifas do banco',
};

// ------------------------------------------------------------------ lançamentos

export type Lado = 'D' | 'C';
export type OrigemDoLancamento =
  | 'MANUAL'
  | 'FATURAMENTO'
  | 'RECEBIMENTO'
  | 'DESPESA'
  | 'PAGAMENTO'
  | 'ESTORNO'
  | 'PERDA'
  | 'ENCERRAMENTO';

export const ORIGENS_DO_LANCAMENTO: Record<OrigemDoLancamento, string> = {
  MANUAL: 'Manual',
  FATURAMENTO: 'Faturamento',
  RECEBIMENTO: 'Recebimento',
  DESPESA: 'Despesa',
  PAGAMENTO: 'Pagamento',
  ESTORNO: 'Estorno',
  PERDA: 'Perda com cliente',
  ENCERRAMENTO: 'Encerramento do exercício',
};

export interface Partida {
  contaId: string;
  contaCodigo: string | null;
  contaNome: string | null;
  lado: Lado;
  valor: number;
}

export interface Lancamento {
  id: string;
  numero: number;
  data: string;
  historico: string;
  documento: string | null;
  origem: OrigemDoLancamento;
  origemId: string | null;
  estornoDe: string | null;
  estornadoPor: string | null;
  valor: number;
  partidas: Partida[];
  criadoEm: string;
  criadoPor: string;
}

export interface NovoLancamento {
  data: string;
  historico: string;
  documento: string | null;
  partidas: { contaId: string; lado: Lado; valor: number }[];
}

// ------------------------------------------------------------------ receitas (cobranças)

export type StatusDaCobranca = 'PENDENTE' | 'VENCIDA' | 'RECEBIDA' | 'CANCELADA' | 'PERDIDA';
export type FormaDePagamento = 'BOLETO' | 'PIX' | 'CARTAO' | 'INDEFINIDA';

export const STATUS_COBRANCA: Record<StatusDaCobranca, string> = {
  PENDENTE: 'A vencer',
  VENCIDA: 'Vencida',
  RECEBIDA: 'Recebida',
  CANCELADA: 'Cancelada',
  PERDIDA: 'Baixada como perda',
};

export const FORMAS: Record<FormaDePagamento, string> = {
  INDEFINIDA: 'Cliente escolhe (boleto, Pix ou cartão)',
  BOLETO: 'Boleto',
  PIX: 'Pix',
  CARTAO: 'Cartão de crédito',
};

export const TIPOS_DE_COBRANCA: Record<string, string> = {
  MENSALIDADE: 'Mensalidade',
  IMPLANTACAO: 'Implantação',
  AVULSA: 'Avulsa',
};

export interface Cobranca {
  id: string;
  empresaId: string;
  empresaNome: string | null;
  contratoId: string | null;
  contratoNumero: string | null;
  tipo: 'MENSALIDADE' | 'IMPLANTACAO' | 'AVULSA';
  competencia: string;
  descricao: string;
  valor: number;
  vencimento: string;
  status: StatusDaCobranca;
  diasDeAtraso: number;
  forma: FormaDePagamento;
  gateway: 'MANUAL' | 'ASAAS';
  idExterno: string | null;
  linkPagamento: string | null;
  enviadaEm: string | null;
  erroEnvio: string | null;
  recebidaEm: string | null;
  valorRecebido: number | null;
  tarifa: number | null;
  motivoCancelamento: string | null;
  lancamentoEmissaoId: string | null;
  lancamentoBaixaId: string | null;
  criadoEm: string;
  versao: number;
  /** Já recebido em baixas parciais. */
  valorBaixado: number;
  /** O que falta receber. */
  saldo: number;
  nota: NotaResumo | null;
}

// ------------------------------------------------------------------ notas fiscais (NFS-e)

export type StatusDaNota = 'AGENDADA' | 'AUTORIZADA' | 'ERRO' | 'CANCELANDO' | 'CANCELADA';

export const STATUS_NOTA: Record<StatusDaNota, string> = {
  AGENDADA: 'Na prefeitura',
  AUTORIZADA: 'Autorizada',
  ERRO: 'Com erro',
  CANCELANDO: 'Cancelando',
  CANCELADA: 'Cancelada',
};

export interface NotaResumo {
  id: string;
  status: StatusDaNota;
  numero: string | null;
  emitidaEm: string | null;
  pdfUrl: string | null;
  erro: string | null;
}

export interface NotaFiscal {
  id: string;
  cobrancaId: string;
  empresaId: string;
  empresaNome: string | null;
  status: StatusDaNota;
  valor: number;
  descricao: string;
  competencia: string;
  gateway: 'MANUAL' | 'ASAAS';
  idExterno: string | null;
  numero: string | null;
  codigoVerificacao: string | null;
  pdfUrl: string | null;
  xmlUrl: string | null;
  emitidaEm: string | null;
  erro: string | null;
  motivoCancelamento: string | null;
  lancamentoTributosId: string | null;
  criadoEm: string;
  criadoPor: string;
  atualizadoEm: string;
}

export type MomentoDaNota = 'EMISSAO' | 'RECEBIMENTO' | 'MANUAL';

export const MOMENTOS_DA_NOTA: Record<MomentoDaNota, string> = {
  RECEBIMENTO: 'Quando a cobrança é paga',
  EMISSAO: 'Quando a cobrança é gerada',
  MANUAL: 'Só quando alguém pedir',
};

export interface ConfiguracaoNfse {
  ativa: boolean;
  emitirQuando: MomentoDaNota;
  emitirDesde: string;
  servicoMunicipalId: string | null;
  servicoMunicipalCodigo: string | null;
  servicoMunicipalNome: string | null;
  descricaoServico: string;
  observacoes: string | null;
  iss: number;
  pis: number;
  cofins: number;
  csll: number;
  ir: number;
  inss: number;
  nbsCodigo: string | null;
  situacaoTributaria: string | null;
  classificacaoTributaria: string | null;
  indicadorOperacao: string | null;
  provisionarTributos: boolean;
  aliquotaProvisao: number;
  emissorConfigurado: boolean;
  atualizadoEm: string | null;
  atualizadoPor: string | null;
  versao: number;
}

// ------------------------------------------------------------------ fechamento

export type SituacaoDoExercicio = 'ABERTO' | 'ENCERRADO' | 'REABERTO';

export interface Exercicio {
  ano: number;
  situacao: SituacaoDoExercicio;
  resultado: number;
  registro: {
    encerradoEm: string | null;
    encerradoPor: string | null;
    reabertoEm: string | null;
    reabertoPor: string | null;
    motivoReabertura: string | null;
    lancamentoId: string | null;
  } | null;
  podeEncerrar: boolean;
  podeReabrir: boolean;
  motivoSemEncerrar: string | null;
}

export interface Fechamento {
  bloqueadoAte: string | null;
  exercicios: Exercicio[];
}

/** Fatura vista pelo cliente no Smart Cloud. */
export interface Fatura {
  id: string;
  descricao: string;
  competencia: string;
  vencimento: string;
  valor: number;
  saldo: number;
  status: 'PENDENTE' | 'VENCIDA' | 'RECEBIDA';
  diasDeAtraso: number;
  linkPagamento: string | null;
  pagaEm: string | null;
  nota: { numero: string | null; emitidaEm: string | null; codigoVerificacao: string | null; pdfUrl: string | null; xmlUrl: string | null } | null;
}

export interface NovaCobranca {
  empresaId: string;
  descricao: string;
  valor: number;
  vencimento: string;
  competencia: string | null;
  forma: FormaDePagamento | null;
  contaReceitaId: string | null;
  enviarAoBanco: boolean;
}

export interface Recebimento {
  data: string;
  valorRecebido: number;
  tarifa: number | null;
  contaId: string | null;
}

export interface SituacaoDoCliente {
  empresaId: string;
  razaoSocial: string | null;
  inadimplente: boolean;
  emAberto: number;
  vencido: number;
  cobrancasVencidas: number;
  maiorAtrasoDias: number;
  proximoVencimento: string | null;
  recebido12Meses: number;
  ultimoRecebimento: string | null;
}

export interface ResumoDaRotina {
  geradas: number;
  enviadas: number;
  errosDeEnvio: number;
  recebidas: number;
  canceladas: number;
  vencidas: number;
  bancoConfigurado: boolean;
  notasEmitidas: number;
  notasComErro: number;
}

// ------------------------------------------------------------------ despesas

export type StatusDaDespesa = 'PENDENTE' | 'PAGA' | 'CANCELADA';

export const STATUS_DESPESA: Record<StatusDaDespesa, string> = {
  PENDENTE: 'A pagar',
  PAGA: 'Paga',
  CANCELADA: 'Cancelada',
};

export interface Despesa {
  id: string;
  descricao: string;
  fornecedor: string | null;
  documento: string | null;
  contaId: string;
  contaCodigo: string | null;
  contaNome: string | null;
  competencia: string;
  vencimento: string;
  valor: number;
  status: StatusDaDespesa;
  atrasada: boolean;
  pagaEm: string | null;
  contaPagamentoId: string | null;
  observacoes: string | null;
  lancamentoPagamentoId?: string | null;
  criadoEm: string;
  versao: number;
}

export interface NovaDespesa {
  descricao: string;
  fornecedor: string | null;
  documento: string | null;
  contaId: string;
  competencia: string | null;
  vencimento: string;
  valor: number;
  observacoes: string | null;
  pagaEm: string | null;
  contaPagamentoId: string | null;
}

// ------------------------------------------------------------------ configuração e resumo

export interface ConfiguracaoFinanceira {
  diaVencimento: number;
  antecedenciaDias: number;
  forma: FormaDePagamento;
  multaPercentual: number;
  jurosMensal: number;
  faturarDesde: string;
  envioAutomatico: boolean;
  bancoConfigurado: boolean;
  atualizadoEm: string | null;
  atualizadoPor: string | null;
  versao: number;
}

export interface ResumoFinanceiro {
  saldoDisponivel: number;
  aReceber: number;
  vencido: number;
  clientesInadimplentes: number;
  aPagar: number;
  aPagarVencido: number;
  receitaDoMes: number;
  despesasDoMes: number;
  resultadoDoMes: number;
  recebidoNoMes: number;
  pagoNoMes: number;
}

// ------------------------------------------------------------------ relatórios

export interface Razao {
  de: string;
  ate: string;
  natureza: Natureza;
  saldoInicial: number;
  linhas: {
    lancamentoId: string;
    numero: number;
    data: string;
    historico: string;
    documento: string | null;
    origem: OrigemDoLancamento;
    contrapartida: string;
    entrada: number;
    saida: number;
    saldo: number;
  }[];
  totalEntradas: number;
  totalSaidas: number;
  saldoFinal: number;
}

export interface Balancete {
  de: string;
  ate: string;
  linhas: {
    contaId: string;
    codigo: string;
    nome: string;
    nivel: number;
    tipo: TipoDeConta;
    grupo: GrupoContabil;
    natureza: Natureza;
    saldoAnterior: number;
    debitos: number;
    creditos: number;
    saldoAtual: number;
  }[];
  totalDebitos: number;
  totalCreditos: number;
  saldosDevedores: number;
  saldosCredores: number;
  fechado: boolean;
}

export interface LinhaDoBalanco {
  contaId: string;
  codigo: string;
  nome: string;
  nivel: number;
  tipo: TipoDeConta;
  valor: number;
}

export interface Balanco {
  ate: string;
  ativo: LinhaDoBalanco[];
  passivo: LinhaDoBalanco[];
  patrimonioLiquido: LinhaDoBalanco[];
  resultadoDoPeriodo: number;
  totalAtivo: number;
  totalPassivo: number;
  totalPatrimonioLiquido: number;
  totalPassivoEPatrimonio: number;
  fechado: boolean;
}

export interface Dre {
  de: string;
  ate: string;
  secoes: {
    classe: ClasseDre;
    rotulo: string;
    total: number;
    contas: { contaId: string; codigo: string; nome: string; valor: number }[];
  }[];
  receitaLiquida: number;
  lucroBruto: number;
  resultadoOperacional: number;
  resultadoAntesDosTributos: number;
  resultadoLiquido: number;
}

export interface FluxoDeCaixa {
  de: string;
  ate: string;
  saldoInicial: number;
  atividades: {
    atividade: AtividadeDoFluxo;
    rotulo: string;
    entradas: { contaId: string; codigo: string; nome: string; valor: number }[];
    saidas: { contaId: string; codigo: string; nome: string; valor: number }[];
    totalEntradas: number;
    totalSaidas: number;
    liquido: number;
  }[];
  variacao: number;
  saldoFinal: number;
  meses: { mes: string; entradas: number; saidas: number; saldoFinal: number }[];
}

export type TipoDeRelatorio = 'livro-caixa' | 'razao' | 'balancete' | 'balanco' | 'dre' | 'fluxo-de-caixa';

export const RELATORIOS: Record<TipoDeRelatorio, string> = {
  'livro-caixa': 'Livro-caixa',
  razao: 'Razão de uma conta',
  balancete: 'Balancete de verificação',
  balanco: 'Balanço patrimonial',
  dre: 'DRE',
  'fluxo-de-caixa': 'Fluxo de caixa',
};

function versao(v: number): { headers: HttpHeaders } {
  return { headers: new HttpHeaders({ 'If-Match': `"${v}"` }) };
}

function parametros(valores: Record<string, string | boolean | null | undefined>): HttpParams {
  let p = new HttpParams();
  for (const [k, v] of Object.entries(valores)) {
    if (v !== null && v !== undefined && v !== '') p = p.set(k, String(v));
  }
  return p;
}

/** Financeiro da Performa (Service Manager): escrituração, receitas, despesas e relatórios. */
@Injectable({ providedIn: 'root' })
export class FinanceiroApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/financeiro';

  resumo(): Observable<ResumoFinanceiro> {
    return this.http.get<ResumoFinanceiro>(`${this.base}/resumo`);
  }

  // plano de contas
  contas(comSaldos = false): Observable<Conta[]> {
    return this.http.get<Conta[]>(`${this.base}/contas`, { params: parametros({ saldos: comSaldos || null }) });
  }

  criarConta(dados: DadosConta): Observable<Conta> {
    return this.http.post<Conta>(`${this.base}/contas`, dados);
  }

  atualizarConta(conta: Conta, dados: DadosConta): Observable<Conta> {
    return this.http.put<Conta>(`${this.base}/contas/${conta.id}`, dados, versao(conta.versao));
  }

  excluirConta(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/contas/${id}`);
  }

  definirPapel(papel: string, contaId: string): Observable<Conta> {
    return this.http.put<Conta>(`${this.base}/contas/papeis/${papel}`, { contaId });
  }

  // lançamentos
  lancamentos(filtro: { de?: string; ate?: string; contaId?: string; origem?: string; busca?: string } = {}): Observable<Lancamento[]> {
    return this.http.get<Lancamento[]>(`${this.base}/lancamentos`, { params: parametros(filtro) });
  }

  lancar(l: NovoLancamento): Observable<Lancamento> {
    return this.http.post<Lancamento>(`${this.base}/lancamentos`, l);
  }

  estornar(id: string, motivo: string, data?: string): Observable<Lancamento> {
    return this.http.post<Lancamento>(`${this.base}/lancamentos/${id}/acoes/estornar`, { motivo, data: data ?? null });
  }

  // receitas
  cobrancas(filtro: { status?: StatusDaCobranca | null; empresaId?: string; de?: string; ate?: string } = {}): Observable<Cobranca[]> {
    return this.http.get<Cobranca[]>(`${this.base}/cobrancas`, { params: parametros(filtro) });
  }

  criarCobranca(c: NovaCobranca): Observable<Cobranca> {
    return this.http.post<Cobranca>(`${this.base}/cobrancas`, c);
  }

  receber(id: string, r: Recebimento): Observable<Cobranca> {
    return this.http.post<Cobranca>(`${this.base}/cobrancas/${id}/acoes/receber`, r);
  }

  cancelarCobranca(id: string, motivo: string): Observable<Cobranca> {
    return this.http.post<Cobranca>(`${this.base}/cobrancas/${id}/acoes/cancelar`, { motivo });
  }

  receberParcial(id: string, r: Recebimento): Observable<Cobranca> {
    return this.http.post<Cobranca>(`${this.base}/cobrancas/${id}/acoes/receber-parcial`, r);
  }

  desfazerRecebimento(id: string, motivo: string): Observable<Cobranca> {
    return this.http.post<Cobranca>(`${this.base}/cobrancas/${id}/acoes/desfazer-recebimento`, { motivo });
  }

  baixarComoPerda(id: string, motivo: string): Observable<Cobranca> {
    return this.http.post<Cobranca>(`${this.base}/cobrancas/${id}/acoes/baixar-perda`, { motivo });
  }

  emitirNota(id: string): Observable<Cobranca> {
    return this.http.post<Cobranca>(`${this.base}/cobrancas/${id}/acoes/emitir-nota`, {});
  }

  notas(filtro: { status?: StatusDaNota | null; empresaId?: string; de?: string; ate?: string } = {}): Observable<NotaFiscal[]> {
    return this.http.get<NotaFiscal[]>(`${this.base}/notas-fiscais`, { params: parametros(filtro) });
  }

  cancelarNota(id: string, motivo: string): Observable<NotaFiscal> {
    return this.http.post<NotaFiscal>(`${this.base}/notas-fiscais/${id}/acoes/cancelar`, { motivo });
  }

  sincronizarNotas(): Observable<void> {
    return this.http.post<void>(`${this.base}/notas-fiscais/acoes/sincronizar`, {});
  }

  configuracaoNfse(): Observable<ConfiguracaoNfse> {
    return this.http.get<ConfiguracaoNfse>(`${this.base}/configuracao/nfse`);
  }

  salvarConfiguracaoNfse(c: ConfiguracaoNfse): Observable<ConfiguracaoNfse> {
    return this.http.put<ConfiguracaoNfse>(`${this.base}/configuracao/nfse`, c, versao(c.versao));
  }

  fechamento(): Observable<Fechamento> {
    return this.http.get<Fechamento>(`${this.base}/fechamento`);
  }

  bloquearAte(ate: string | null): Observable<Fechamento> {
    return this.http.put<Fechamento>(`${this.base}/fechamento/bloqueio`, { ate });
  }

  encerrarExercicio(ano: number): Observable<Exercicio> {
    return this.http.post<Exercicio>(`${this.base}/fechamento/exercicios/${ano}/acoes/encerrar`, {});
  }

  reabrirExercicio(ano: number, motivo: string): Observable<Exercicio> {
    return this.http.post<Exercicio>(`${this.base}/fechamento/exercicios/${ano}/acoes/reabrir`, { motivo });
  }

  enviarAoBanco(id: string): Observable<Cobranca> {
    return this.http.post<Cobranca>(`${this.base}/cobrancas/${id}/acoes/enviar`, {});
  }

  executarRotina(): Observable<ResumoDaRotina> {
    return this.http.post<ResumoDaRotina>(`${this.base}/faturamento/acoes/executar`, {});
  }

  adimplencia(): Observable<SituacaoDoCliente[]> {
    return this.http.get<SituacaoDoCliente[]>(`${this.base}/adimplencia`);
  }

  // despesas
  despesas(filtro: { status?: StatusDaDespesa | null; de?: string; ate?: string } = {}): Observable<Despesa[]> {
    return this.http.get<Despesa[]>(`${this.base}/despesas`, { params: parametros(filtro) });
  }

  registrarDespesa(d: NovaDespesa): Observable<Despesa> {
    return this.http.post<Despesa>(`${this.base}/despesas`, d);
  }

  pagar(id: string, data: string, contaId: string | null): Observable<Despesa> {
    return this.http.post<Despesa>(`${this.base}/despesas/${id}/acoes/pagar`, { data, contaId });
  }

  desfazerPagamento(id: string, motivo: string): Observable<Despesa> {
    return this.http.post<Despesa>(`${this.base}/despesas/${id}/acoes/desfazer-pagamento`, { motivo });
  }

  cancelarDespesa(id: string): Observable<Despesa> {
    return this.http.post<Despesa>(`${this.base}/despesas/${id}/acoes/cancelar`, {});
  }

  // configuração
  configuracao(): Observable<ConfiguracaoFinanceira> {
    return this.http.get<ConfiguracaoFinanceira>(`${this.base}/configuracao`);
  }

  salvarConfiguracao(c: ConfiguracaoFinanceira): Observable<ConfiguracaoFinanceira> {
    return this.http.put<ConfiguracaoFinanceira>(`${this.base}/configuracao`, c, versao(c.versao));
  }

  // relatórios
  livroCaixa(de: string, ate: string, contaId?: string | null): Observable<Razao> {
    return this.http.get<Razao>(`${this.base}/relatorios/livro-caixa`, { params: parametros({ de, ate, contaId }) });
  }

  razao(contaId: string, de: string, ate: string): Observable<Razao> {
    return this.http.get<Razao>(`${this.base}/relatorios/razao`, { params: parametros({ contaId, de, ate }) });
  }

  balancete(de: string, ate: string, comZeradas = false): Observable<Balancete> {
    return this.http.get<Balancete>(`${this.base}/relatorios/balancete`, {
      params: parametros({ de, ate, comZeradas: comZeradas || null }),
    });
  }

  balanco(ate: string): Observable<Balanco> {
    return this.http.get<Balanco>(`${this.base}/relatorios/balanco`, { params: parametros({ ate }) });
  }

  dre(de: string, ate: string): Observable<Dre> {
    return this.http.get<Dre>(`${this.base}/relatorios/dre`, { params: parametros({ de, ate }) });
  }

  fluxoDeCaixa(de: string, ate: string): Observable<FluxoDeCaixa> {
    return this.http.get<FluxoDeCaixa>(`${this.base}/relatorios/fluxo-de-caixa`, { params: parametros({ de, ate }) });
  }
}

/** Faturas e notas da própria empresa (Smart Cloud). */
@Injectable({ providedIn: 'root' })
export class MinhasFaturasApi {
  private readonly http = inject(HttpClient);

  listar(): Observable<Fatura[]> {
    return this.http.get<Fatura[]>('/api/v1/minha-empresa/faturas');
  }
}

// ------------------------------------------------------------------ utilidades

/** Data local em ISO (aaaa-mm-dd), sem passar por UTC. */
export function dataIso(d = new Date()): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

/** Primeiro e último dia do mês de {@code d}. */
export function mesDe(d = new Date()): { de: string; ate: string } {
  return {
    de: dataIso(new Date(d.getFullYear(), d.getMonth(), 1)),
    ate: dataIso(new Date(d.getFullYear(), d.getMonth() + 1, 0)),
  };
}

/** "2026-12-17" → "17/12/2026". */
export function dataBr(iso: string | null | undefined): string {
  if (!iso) return '—';
  const [a, m, d] = iso.substring(0, 10).split('-');
  return `${d}/${m}/${a}`;
}

/** "2026-12-01" → "dez/2026". */
export function competencia(iso: string): string {
  const meses = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez'];
  const [a, m] = iso.split('-');
  return `${meses[Number(m) - 1]}/${a}`;
}

/** Linhas → CSV com ponto e vírgula e vírgula decimal (abre direto no Excel em português). */
export function csv(cabecalho: string[], linhas: (string | number | null | undefined)[][]): string {
  const celula = (v: string | number | null | undefined) => {
    if (v === null || v === undefined) return '';
    const t = typeof v === 'number' ? v.toFixed(2).replace('.', ',') : v;
    return /[;"\n]/.test(t) ? `"${t.replace(/"/g, '""')}"` : t;
  };
  return '\uFEFF' + [cabecalho, ...linhas].map((l) => l.map(celula).join(';')).join('\r\n');
}

/** Baixa um texto como arquivo. */
export function baixarArquivo(nome: string, conteudo: string, tipo = 'text/csv;charset=utf-8'): void {
  const url = URL.createObjectURL(new Blob([conteudo], { type: tipo }));
  const a = document.createElement('a');
  a.href = url;
  a.download = nome;
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

/** Contas analíticas e ativas, para escolher num lançamento (opcionalmente só de alguns grupos). */
export function contasLancaveis(contas: Conta[], grupos?: GrupoContabil[]): Conta[] {
  return contas.filter((c) => c.tipo === 'ANALITICA' && c.ativa && (!grupos || grupos.includes(c.grupo)));
}
