import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Tipos e chamadas de contratos e modelos (espelham docs/api/openapi.yaml). */

export type StatusContrato = 'RASCUNHO' | 'AGUARDANDO_ASSINATURA' | 'ASSINADO' | 'ATIVO' | 'CANCELADO';
export type IndiceReajuste = 'IPCA' | 'IGPM';

export const STATUS_CONTRATO: Record<StatusContrato, string> = {
  RASCUNHO: 'Rascunho',
  AGUARDANDO_ASSINATURA: 'Aguardando aceite',
  ASSINADO: 'Aceito',
  ATIVO: 'Ativo',
  CANCELADO: 'Cancelado',
};

export const INDICES: Record<IndiceReajuste, string> = { IPCA: 'IPCA', IGPM: 'IGP-M' };

/** Classe do badge de cada status (sempre com texto, nunca só cor). */
export function classeDoStatus(s: StatusContrato): string {
  return s === 'ATIVO' ? 'ok' : s === 'AGUARDANDO_ASSINATURA' ? 'alerta-leve' : s === 'ASSINADO' ? 'destaque' : '';
}

export interface ItemContrato {
  descricao: string;
  quantidade: number;
  valorUnitario: number;
  valorImplantacao: number | null;
  valorMensal?: number;
}

export interface DadosContrato {
  modeloId: string;
  signatarioId: string | null;
  vigenciaInicio: string | null;
  vigenciaMeses: number;
  renovacaoAutomatica: boolean;
  indiceReajuste: IndiceReajuste;
  avisoPrevioDias: number;
  fidelidadeMeses: number | null;
  itens: ItemContrato[];
  variaveisManuais: Record<string, string>;
}

export interface ContratoResumo {
  id: string;
  empresaId: string;
  empresa: string | null;
  numero: string;
  status: StatusContrato;
  vigenciaInicio: string | null;
  valorMensalTotal: number;
  atualizadoEm: string;
}

export interface MudancaDeStatus {
  de: StatusContrato | null;
  para: StatusContrato;
  motivo: string | null;
  atorTipo: 'OPERADOR' | 'CLIENTE' | 'SISTEMA';
  em: string;
}

export interface Contrato {
  id: string;
  empresaId: string;
  numero: string;
  status: StatusContrato;
  /** Só o time Performa recebe. */
  modelo: { id: string; nome: string; versao: number; variaveisManuais: string[] } | null;
  signatarioId: string | null;
  vigenciaInicio: string | null;
  vigenciaFim: string | null;
  vigenciaMeses: number;
  renovacaoAutomatica: boolean;
  indiceReajuste: IndiceReajuste;
  avisoPrevioDias: number;
  fidelidadeMeses: number | null;
  itens: ItemContrato[];
  valorMensalTotal: number;
  valorImplantacaoTotal: number;
  variaveisManuais: Record<string, string>;
  documento: {
    hashSha256: string;
    geradoEm: string;
    tamanho: number;
    provedorAssinatura: string;
    aceite: { em: string; usuarioId: string; ip: string | null } | null;
  } | null;
  ativadoEm: string | null;
  historico: MudancaDeStatus[];
  criadoEm: string;
  atualizadoEm: string;
  versao: number;
}

export interface Previa {
  html: string | null;
  pendencias: string[];
}

export interface ModeloResumo {
  id: string;
  nome: string;
  descricao: string | null;
  versaoPublicada: number | null;
  publicadaEm: string | null;
  temRascunho: boolean;
  atualizadoEm: string;
}

export interface ModeloDocumento {
  id: string;
  nome: string;
  descricao: string | null;
  corpo: string;
  temRascunho: boolean;
  versoes: { id: string; numero: number; publicadaEm: string; variaveisManuais: string[] }[];
  atualizadoEm: string;
  versao: number;
}

export interface VariavelDoModelo {
  nome: string;
  descricao: string;
  grupo: string;
  obrigatoria: boolean;
}

export interface CatalogoDeVariaveis {
  variaveis: VariavelDoModelo[];
  camposDoItem: VariavelDoModelo[];
  funcoes: { nome: string; exemplo: string; resultado: string }[];
}

function versao(v: number): { headers: HttpHeaders } {
  return { headers: new HttpHeaders({ 'If-Match': `"${v}"` }) };
}

/** Modelos de contrato (Service Manager). */
@Injectable({ providedIn: 'root' })
export class ModelosApi {
  private readonly http = inject(HttpClient);

  listar(): Observable<ModeloResumo[]> {
    return this.http.get<ModeloResumo[]>('/api/v1/modelos');
  }

  buscar(id: string): Observable<ModeloDocumento> {
    return this.http.get<ModeloDocumento>(`/api/v1/modelos/${id}`);
  }

  criar(dados: { nome: string; descricao: string | null; corpo: string }): Observable<ModeloDocumento> {
    return this.http.post<ModeloDocumento>('/api/v1/modelos', dados);
  }

  salvar(m: ModeloDocumento, dados: { nome: string; descricao: string | null; corpo: string }): Observable<ModeloDocumento> {
    return this.http.put<ModeloDocumento>(`/api/v1/modelos/${m.id}`, dados, versao(m.versao));
  }

  publicar(m: ModeloDocumento): Observable<ModeloDocumento> {
    return this.http.post<ModeloDocumento>(`/api/v1/modelos/${m.id}/acoes/publicar`, null, versao(m.versao));
  }

  preVisualizar(corpo: string): Observable<Previa> {
    return this.http.post<Previa>('/api/v1/modelos/pre-visualizacao', { corpo });
  }

  variaveis(): Observable<CatalogoDeVariaveis> {
    return this.http.get<CatalogoDeVariaveis>('/api/v1/modelos/variaveis');
  }
}

/** Contratos pela visão do time Performa. */
@Injectable({ providedIn: 'root' })
export class ContratosApi {
  private readonly http = inject(HttpClient);

  todos(status?: StatusContrato | null): Observable<ContratoResumo[]> {
    const params = status ? new HttpParams().set('status', status) : undefined;
    return this.http.get<ContratoResumo[]>('/api/v1/contratos', { params });
  }

  daEmpresa(empresaId: string): Observable<ContratoResumo[]> {
    return this.http.get<ContratoResumo[]>(this.base(empresaId));
  }

  buscar(empresaId: string, id: string): Observable<Contrato> {
    return this.http.get<Contrato>(`${this.base(empresaId)}/${id}`);
  }

  criar(empresaId: string, dados: DadosContrato): Observable<Contrato> {
    return this.http.post<Contrato>(this.base(empresaId), dados);
  }

  salvar(c: Contrato, dados: DadosContrato): Observable<Contrato> {
    return this.http.put<Contrato>(`${this.base(c.empresaId)}/${c.id}`, dados, versao(c.versao));
  }

  preVisualizar(c: Contrato): Observable<Previa> {
    return this.http.get<Previa>(`${this.base(c.empresaId)}/${c.id}/pre-visualizacao`);
  }

  acao(c: Contrato, acao: 'enviar-assinatura' | 'reabrir' | 'cancelar' | 'ativar', motivo?: string): Observable<Contrato> {
    return this.http.post<Contrato>(`${this.base(c.empresaId)}/${c.id}/acoes/${acao}`,
      motivo === undefined ? null : { motivo }, versao(c.versao));
  }

  urlDoPdf(c: { empresaId: string; id: string }): string {
    return `${this.base(c.empresaId)}/${c.id}/documento.pdf`;
  }

  private base(empresaId: string): string {
    return `/api/v1/empresas/${empresaId}/contratos`;
  }
}

/** Contratos da própria empresa (Smart Cloud). */
@Injectable({ providedIn: 'root' })
export class MeusContratosApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/minha-empresa/contratos';

  listar(): Observable<ContratoResumo[]> {
    return this.http.get<ContratoResumo[]>(this.base);
  }

  buscar(id: string): Observable<Contrato> {
    return this.http.get<Contrato>(`${this.base}/${id}`);
  }

  aceitar(c: Contrato): Observable<Contrato> {
    return this.http.post<Contrato>(`${this.base}/${c.id}/acoes/aceitar`, {
      hashSha256: c.documento?.hashSha256,
      concordo: true,
    });
  }

  recusar(c: Contrato, motivo: string): Observable<Contrato> {
    return this.http.post<Contrato>(`${this.base}/${c.id}/acoes/recusar`, { motivo });
  }

  urlDoPdf(id: string): string {
    return `${this.base}/${id}/documento.pdf`;
  }
}

const MOEDA = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

export function formatarMoeda(v: number | null | undefined): string {
  return v == null ? '—' : MOEDA.format(v).replace(/ /g, ' ');
}

/** Lista do Problem Details ("pendencias") de um 422, se houver. */
export function pendenciasDoErro(erro: unknown): string[] {
  const corpo = (erro as { error?: { pendencias?: unknown } })?.error;
  return Array.isArray(corpo?.pendencias) ? (corpo.pendencias as string[]) : [];
}

/**
 * Texto de partida para o primeiro modelo. É um rascunho de estrutura, não um contrato revisado: o jurídico
 * deve ajustar as cláusulas antes de publicar.
 */
export const MODELO_INICIAL = `<h1>Contrato de Prestação de Serviços nº {{contrato.numero}}</h1>

<p><strong>CONTRATADA:</strong> {{performa.razao_social}}, inscrita no CNPJ sob o nº {{documento performa.documento}}, com sede em {{performa.endereco}}.</p>

<p><strong>CONTRATANTE:</strong> {{empresa.razao_social}}, inscrita no CNPJ/CPF sob o nº {{documento empresa.documento}}, com sede em {{empresa.endereco.completo}}, neste ato representada por {{signatario.nome}}{{#if signatario.cargo}}, {{signatario.cargo}}{{/if}}.</p>

<h2>1. Objeto</h2>
<p>A CONTRATADA prestará à CONTRATANTE os serviços descritos abaixo, nas quantidades e valores indicados.</p>
<table>
  <tr><th>Serviço</th><th class="numero">Qtd.</th><th class="numero">Valor unitário</th><th class="numero">Mensal</th><th class="numero">Implantação</th></tr>
  {{#each itens}}
  <tr><td>{{descricao}}</td><td class="numero">{{quantidade}}</td><td class="numero">{{moeda valor_unitario}}</td><td class="numero">{{moeda valor_mensal}}</td><td class="numero">{{moeda valor_implantacao}}</td></tr>
  {{/each}}
</table>

<h2>2. Preço e pagamento</h2>
<p>A CONTRATANTE pagará mensalmente {{moeda contrato.valor_mensal_total}} ({{extenso contrato.valor_mensal_total}}) e, uma única vez, {{moeda contrato.valor_implantacao_total}} ({{extenso contrato.valor_implantacao_total}}) pela implantação.</p>

<h2>3. Vigência e reajuste</h2>
<p>Este contrato vigora por {{contrato.vigencia_meses}} ({{numero_extenso contrato.vigencia_meses}}) meses, de {{data_extenso contrato.vigencia_inicio}} a {{data_extenso contrato.vigencia_fim}}{{#if contrato.renovacao_automatica}}, renovando-se automaticamente por períodos iguais se nenhuma das partes se manifestar{{/if}}. Os valores serão reajustados anualmente pelo {{contrato.indice_reajuste}}.</p>
{{#if contrato.fidelidade_meses}}<p>As partes acordam fidelidade de {{contrato.fidelidade_meses}} meses.</p>{{/if}}

<h2>4. Rescisão</h2>
<p>Qualquer das partes pode encerrar este contrato mediante aviso prévio de {{contrato.aviso_previo_dias}} dias.</p>

<h2>5. Proteção de dados</h2>
<p>As partes tratarão dados pessoais conforme a Lei nº 13.709/2018 (LGPD), apenas para a execução deste contrato.</p>

<h2>6. Foro</h2>
<p>Fica eleito o foro da comarca de São Paulo/SP.</p>

<p>São Paulo, {{data_extenso hoje}}.</p>

<div class="assinaturas">
  <div class="assinatura">{{performa.razao_social}}</div>
  <div class="assinatura">{{empresa.razao_social}}<br/>{{signatario.nome}}</div>
</div>
`;
