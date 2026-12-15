import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Origem } from './modelo';
import { OrigemDoLead } from './captura';

export type Canal =
  | 'FACEBOOK'
  | 'INSTAGRAM'
  | 'LINKEDIN'
  | 'WHATSAPP'
  | 'GOOGLE'
  | 'SITE'
  | 'INDICACAO'
  | 'EVENTO'
  | 'PROSPECCAO'
  | 'OUTRO';
export type EstagioDoLead =
  'NOVO' | 'EM_CONTATO' | 'QUALIFICADO' | 'PROPOSTA' | 'NEGOCIACAO' | 'GANHO' | 'PERDIDO';
export type TipoDeTarefa = 'LIGACAO' | 'WHATSAPP' | 'EMAIL' | 'REUNIAO' | 'MENSAGEM_REDE' | 'OUTRO';
export type TipoDeInteracao =
  | 'NOTA'
  | 'LIGACAO'
  | 'WHATSAPP'
  | 'EMAIL'
  | 'REUNIAO'
  | 'MENSAGEM_REDE'
  | 'ESTAGIO'
  | 'TAREFA_CONCLUIDA'
  | 'CONVERSAO'
  | 'CRIACAO';

/** Alguém do time Performa (responsável, autor). O nome é o que estava no cadastro quando foi gravado. */
export interface PessoaDoTime {
  id: string;
  nome: string | null;
}

export interface DadosLead {
  nome: string;
  empresa: string | null;
  documento: string | null;
  cargo: string | null;
  email: string | null;
  telefone: string | null;
  whatsapp: string | null;
  canal: Canal;
  campanha: string | null;
  valorEstimado: number | null;
  observacoes: string | null;
  responsavelId: string | null;
  responsavelNome: string | null;
}

export interface Lead extends Omit<DadosLead, 'responsavelId' | 'responsavelNome'> {
  id: string;
  estagio: EstagioDoLead;
  estagioDesde: string;
  motivoPerda: string | null;
  responsavel: PessoaDoTime | null;
  /** Preenchido quando o lead virou empresa (cliente). */
  empresaId: string | null;
  /** Chegou pela captura automática (anúncio, formulário), não pelo cadastro manual. */
  capturado: boolean;
  /** Parâmetros UTM do link de onde veio (só nos capturados). */
  origem: OrigemDoLead | null;
  criadoEm: string;
  atualizadoEm: string;
  versao: number;
  /** Resumo das tarefas em aberto; só vem na lista do funil. */
  proximaTarefaEm: string | null;
  tarefasAbertas: number;
  tarefasAtrasadas: number;
}

export interface Tarefa {
  id: string;
  leadId: string;
  tipo: TipoDeTarefa;
  titulo: string;
  venceEm: string;
  responsavel: PessoaDoTime | null;
  concluidaEm: string | null;
  criadoEm: string;
  /** Só na lista de tarefas do time (todas os leads). */
  lead: { id: string; nome: string; empresa: string | null; estagio: EstagioDoLead } | null;
}

export interface DadosTarefa {
  tipo: TipoDeTarefa;
  titulo: string;
  venceEm: string;
  responsavelId: string | null;
  responsavelNome: string | null;
}

export interface Interacao {
  id: string;
  tipo: TipoDeInteracao;
  descricao: string;
  autor: PessoaDoTime | null;
  em: string;
}

export const CANAIS: Record<Canal, string> = {
  FACEBOOK: 'Facebook',
  INSTAGRAM: 'Instagram',
  LINKEDIN: 'LinkedIn',
  WHATSAPP: 'WhatsApp',
  GOOGLE: 'Google',
  SITE: 'Site',
  INDICACAO: 'Indicação',
  EVENTO: 'Evento',
  PROSPECCAO: 'Prospecção ativa',
  OUTRO: 'Outro',
};

export const ESTAGIOS_DO_LEAD: Record<EstagioDoLead, string> = {
  NOVO: 'Novo',
  EM_CONTATO: 'Em contato',
  QUALIFICADO: 'Qualificado',
  PROPOSTA: 'Proposta',
  NEGOCIACAO: 'Negociação',
  GANHO: 'Ganho',
  PERDIDO: 'Perdido',
};

/** Colunas do funil, na ordem. Ganho e Perdido encerram o lead. */
export const FUNIL: EstagioDoLead[] = [
  'NOVO',
  'EM_CONTATO',
  'QUALIFICADO',
  'PROPOSTA',
  'NEGOCIACAO',
  'GANHO',
  'PERDIDO',
];

export const TIPOS_DE_TAREFA: Record<TipoDeTarefa, string> = {
  LIGACAO: 'Ligação',
  WHATSAPP: 'WhatsApp',
  EMAIL: 'E-mail',
  REUNIAO: 'Reunião',
  MENSAGEM_REDE: 'Mensagem em rede social',
  OUTRO: 'Outra',
};

export const TIPOS_DE_INTERACAO: Record<TipoDeInteracao, string> = {
  NOTA: 'Nota',
  LIGACAO: 'Ligação',
  WHATSAPP: 'WhatsApp',
  EMAIL: 'E-mail',
  REUNIAO: 'Reunião',
  MENSAGEM_REDE: 'Mensagem em rede social',
  ESTAGIO: 'Estágio',
  TAREFA_CONCLUIDA: 'Tarefa concluída',
  CONVERSAO: 'Virou cliente',
  CRIACAO: 'Cadastro',
};

/** Os tipos que a pessoa registra à mão na linha do tempo. */
export const INTERACOES_MANUAIS: TipoDeInteracao[] = [
  'NOTA',
  'LIGACAO',
  'WHATSAPP',
  'EMAIL',
  'REUNIAO',
  'MENSAGEM_REDE',
];

/** Origem que a empresa recebe ao nascer de um lead (a lista da empresa é mais curta que a de canais). */
export function origemDoCanal(canal: Canal): Origem {
  switch (canal) {
    case 'FACEBOOK':
    case 'INSTAGRAM':
    case 'LINKEDIN':
      return 'REDES_SOCIAIS';
    case 'SITE':
    case 'GOOGLE':
      return 'SITE';
    case 'INDICACAO':
      return 'INDICACAO';
    case 'PROSPECCAO':
    case 'WHATSAPP':
      return 'PROSPECCAO';
    default:
      return 'OUTRO';
  }
}

/** Dias inteiros desde uma data (para "há 3 dias no estágio"). */
export function diasDesde(iso: string, agora = Date.now()): number {
  return Math.max(0, Math.floor((agora - Date.parse(iso)) / 86_400_000));
}

/** Situação do prazo de uma tarefa em aberto, para o selo do cartão e da lista. */
export function prazo(venceEm: string, agora = new Date()): 'ATRASADA' | 'HOJE' | 'PROXIMA' {
  const vence = new Date(venceEm);
  if (vence.getTime() < agora.getTime()) return 'ATRASADA';
  const mesmoDia =
    vence.getFullYear() === agora.getFullYear() &&
    vence.getMonth() === agora.getMonth() &&
    vence.getDate() === agora.getDate();
  return mesmoDia ? 'HOJE' : 'PROXIMA';
}

function versao(v: number): { headers: HttpHeaders } {
  return { headers: new HttpHeaders({ 'If-Match': `"${v}"` }) };
}

/** Pessoa no rodízio dos leads capturados. {@code proximo}: é a vez dela. */
export interface ParticipanteDoRodizio extends PessoaDoTime {
  ultimoLeadEm: string | null;
  proximo: boolean;
}

export interface FiltroDoFunil {
  canal?: Canal | null;
  /** 'eu' = do usuário logado. */
  responsavel?: string | null;
  busca?: string | null;
}

/** Funil de vendas do time Performa (Service Manager > Vendas). */
@Injectable({ providedIn: 'root' })
export class VendasApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/vendas';

  leads(filtro: FiltroDoFunil = {}): Observable<Lead[]> {
    let params = new HttpParams();
    if (filtro.canal) params = params.set('canal', filtro.canal);
    if (filtro.responsavel) params = params.set('responsavel', filtro.responsavel);
    if (filtro.busca?.trim()) params = params.set('busca', filtro.busca.trim());
    return this.http.get<Lead[]>(`${this.base}/leads`, { params });
  }

  lead(id: string): Observable<Lead> {
    return this.http.get<Lead>(`${this.base}/leads/${id}`);
  }

  criar(dados: DadosLead): Observable<Lead> {
    return this.http.post<Lead>(`${this.base}/leads`, dados);
  }

  atualizar(lead: Lead, dados: DadosLead): Observable<Lead> {
    return this.http.put<Lead>(`${this.base}/leads/${lead.id}`, dados, versao(lead.versao));
  }

  mover(lead: Lead, estagio: EstagioDoLead, motivo?: string): Observable<Lead> {
    return this.http.post<Lead>(
      `${this.base}/leads/${lead.id}/acoes/mover`,
      { estagio, motivo: motivo ?? null },
      versao(lead.versao),
    );
  }

  converter(leadId: string, empresaId: string): Observable<Lead> {
    return this.http.post<Lead>(`${this.base}/leads/${leadId}/acoes/converter`, { empresaId });
  }

  interacoes(leadId: string): Observable<Interacao[]> {
    return this.http.get<Interacao[]>(`${this.base}/leads/${leadId}/interacoes`);
  }

  registrar(leadId: string, tipo: TipoDeInteracao, descricao: string): Observable<Interacao> {
    return this.http.post<Interacao>(`${this.base}/leads/${leadId}/interacoes`, {
      tipo,
      descricao,
    });
  }

  tarefasDoLead(leadId: string): Observable<Tarefa[]> {
    return this.http.get<Tarefa[]>(`${this.base}/leads/${leadId}/tarefas`);
  }

  criarTarefa(leadId: string, dados: DadosTarefa): Observable<Tarefa> {
    return this.http.post<Tarefa>(`${this.base}/leads/${leadId}/tarefas`, dados);
  }

  /** Quem recebe os leads da página de captura e dos anúncios, um de cada vez. */
  rodizio(): Observable<{ participantes: ParticipanteDoRodizio[] }> {
    return this.http.get<{ participantes: ParticipanteDoRodizio[] }>(`${this.base}/rodizio`);
  }

  definirRodizio(pessoas: PessoaDoTime[]): Observable<{ participantes: ParticipanteDoRodizio[] }> {
    return this.http.put<{ participantes: ParticipanteDoRodizio[] }>(`${this.base}/rodizio`, {
      participantes: pessoas.map((p) => ({ id: p.id, nome: p.nome })),
    });
  }

  /** Tarefas em aberto de todos os leads; {@code responsavel = 'eu'} filtra as do usuário logado. */
  tarefas(responsavel?: string | null): Observable<Tarefa[]> {
    const params = responsavel ? new HttpParams().set('responsavel', responsavel) : undefined;
    return this.http.get<Tarefa[]>(`${this.base}/tarefas`, { params });
  }

  atualizarTarefa(id: string, dados: DadosTarefa): Observable<Tarefa> {
    return this.http.put<Tarefa>(`${this.base}/tarefas/${id}`, dados);
  }

  concluir(id: string, nota?: string | null): Observable<Tarefa> {
    return this.http.post<Tarefa>(`${this.base}/tarefas/${id}/acoes/concluir`, {
      nota: nota ?? null,
    });
  }

  reabrir(id: string): Observable<Tarefa> {
    return this.http.post<Tarefa>(`${this.base}/tarefas/${id}/acoes/reabrir`, null);
  }

  excluirTarefa(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/tarefas/${id}`);
  }
}

/** Nomes do time (Auth Server), para escolher responsável. Qualquer pessoa do time pode ler. */
@Injectable({ providedIn: 'root' })
export class TimeApi {
  private readonly http = inject(HttpClient);

  pessoas(): Observable<PessoaDoTime[]> {
    return this.http.get<PessoaDoTime[]>('/api/v1/usuarios/time');
  }
}
