import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Por onde sai um alerta ou lembrete. Slack e Teams vão para o canal do webhook; WhatsApp precisa do número. */
export type CanalDeAlerta = 'SLACK' | 'TEAMS' | 'WHATSAPP_OFICIAL' | 'EVOLUTION';

export interface CanalDisponivel {
  canal: CanalDeAlerta;
  nome: string;
  exigeDestinatario: boolean;
  /** A integração do canal está ligada em Configurações > Integrações. */
  integracaoAtiva: boolean;
}

export interface DestinoDeAlerta {
  canal: CanalDeAlerta;
  /** Número com DDI e DDD (só dígitos) ou grupo da Evolution (…@g.us). Vazio no Slack e no Teams. */
  para: string;
  /** Para mostrar: canal e número com o meio escondido. */
  descricao?: string;
}

export interface RegraDeAlerta {
  tipo: string;
  nome: string;
  descricao: string;
  diario: boolean;
  usaDias: boolean;
  ativa: boolean;
  dias: number | null;
  destinos: DestinoDeAlerta[];
  atualizadoEm: string | null;
  versao: number;
}

export type StatusDoEnvio = 'PENDENTE' | 'ENVIADO' | 'FALHOU';

export interface EnvioDeAlerta {
  id: string;
  origem: string;
  canal: CanalDeAlerta;
  destino: string;
  titulo: string;
  texto: string;
  link: string | null;
  status: StatusDoEnvio;
  tentativas: number;
  proximaTentativa: string | null;
  ultimoErro: string | null;
  criadoEm: string;
  enviadoEm: string | null;
}

export type StatusDoLembrete = 'AGENDADO' | 'DISPARADO' | 'CANCELADO';

export interface Lembrete {
  id: string;
  empresaId: string | null;
  texto: string;
  quando: string;
  destino: DestinoDeAlerta;
  status: StatusDoLembrete;
  criadoPorNome: string | null;
  criadoEm: string;
  disparadoEm: string | null;
}

export const STATUS_DO_ENVIO: Record<StatusDoEnvio, string> = { PENDENTE: 'Na fila', ENVIADO: 'Enviado', FALHOU: 'Falhou' };
export const STATUS_DO_LEMBRETE: Record<StatusDoLembrete, string> = { AGENDADO: 'Agendado', DISPARADO: 'Enviado', CANCELADO: 'Cancelado' };
export const NOME_DO_CANAL: Record<CanalDeAlerta, string> = {
  SLACK: 'Slack',
  TEAMS: 'Microsoft Teams',
  WHATSAPP_OFICIAL: 'WhatsApp oficial',
  EVOLUTION: 'WhatsApp (Evolution)',
};

/** Alertas (Configurações > Alertas) e lembretes do time. */
@Injectable({ providedIn: 'root' })
export class NotificacoesApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/notificacoes';

  alertas(): Observable<{ canais: CanalDisponivel[]; regras: RegraDeAlerta[] }> {
    return this.http.get<{ canais: CanalDisponivel[]; regras: RegraDeAlerta[] }>(`${this.base}/alertas`);
  }

  canais(): Observable<CanalDisponivel[]> {
    return this.http.get<CanalDisponivel[]>(`${this.base}/canais`);
  }

  salvarRegra(r: RegraDeAlerta, dados: { ativa: boolean; dias: number | null; destinos: DestinoDeAlerta[] }): Observable<RegraDeAlerta> {
    return this.http.put<RegraDeAlerta>(`${this.base}/alertas/${r.tipo}`, {
      ...dados,
      destinos: dados.destinos.map((d) => ({ canal: d.canal, para: d.para })),
    }, { headers: new HttpHeaders({ 'If-Match': `"${r.versao}"` }) });
  }

  testar(destino: DestinoDeAlerta): Observable<void> {
    return this.http.post<void>(`${this.base}/teste`, { canal: destino.canal, para: destino.para });
  }

  envios(status?: StatusDoEnvio, limite = 50): Observable<EnvioDeAlerta[]> {
    let params = new HttpParams().set('limite', limite);
    if (status) params = params.set('status', status);
    return this.http.get<EnvioDeAlerta[]>(`${this.base}/envios`, { params });
  }

  reenviar(id: string): Observable<EnvioDeAlerta> {
    return this.http.post<EnvioDeAlerta>(`${this.base}/envios/${id}/reenviar`, null);
  }

  lembretes(empresaId?: string): Observable<Lembrete[]> {
    const params = empresaId ? new HttpParams().set('empresaId', empresaId) : undefined;
    return this.http.get<Lembrete[]>(`${this.base}/lembretes`, { params });
  }

  criarLembrete(dados: { empresaId: string | null; texto: string; quando: string; canal: CanalDeAlerta; para: string }): Observable<Lembrete> {
    return this.http.post<Lembrete>(`${this.base}/lembretes`, dados);
  }

  cancelarLembrete(id: string): Observable<Lembrete> {
    return this.http.post<Lembrete>(`${this.base}/lembretes/${id}/cancelar`, null);
  }
}

/** Número digitado → só dígitos; aceita "+55 (11) 98765-4321". Grupo da Evolution passa como está. */
export function normalizarWhatsapp(v: string): string {
  const t = v.trim();
  return t.endsWith('@g.us') ? t : t.replace(/\D/g, '');
}
