import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export type ProvedorDeAgenda = 'GOOGLE' | 'MICROSOFT';
export type MotivoDaAgenda = 'NAO_CONFIGURADA' | 'AUTORIZACAO_INVALIDA' | 'NAO_CONECTADA' | 'RECONECTAR' | 'INDISPONIVEL';

export interface ConexaoDeAgenda {
  conta: string | null;
  situacao: 'ATIVA' | 'RECONECTAR';
  conectadaEm: string;
}

export interface ProvedorNaAgenda {
  provedor: ProvedorDeAgenda;
  nome: string;
  /** O administrador ligou a integração em Configurações. */
  disponivel: boolean;
  /** O que cadastrar como endereço de retorno no app OAuth do provedor. */
  enderecoDeRetorno: string;
  conexao: ConexaoDeAgenda | null;
}

export interface EventoDeAgenda {
  provedor: ProvedorDeAgenda;
  id: string;
  titulo: string;
  inicio: string;
  /** Exclusivo: um evento de dia inteiro em 14/12 termina em 15/12 00:00. */
  fim: string;
  diaInteiro: boolean;
  local: string | null;
  linkDaReuniao: string | null;
  link: string | null;
}

export interface AvisoDeAgenda {
  provedor: ProvedorDeAgenda;
  conta: string | null;
  motivo: MotivoDaAgenda;
  mensagem: string;
}

export interface ConsultaDeAgenda {
  de: string;
  ate: string;
  eventos: EventoDeAgenda[];
  avisos: AvisoDeAgenda[];
}

export const NOME_CURTO_DO_PROVEDOR: Record<ProvedorDeAgenda, string> = { GOOGLE: 'Google', MICROSOFT: 'Outlook' };

/** O que mostrar quando a volta do Google ou da Microsoft chega com {@code conexao=erro&motivo=...}. */
export const ERRO_AO_CONECTAR: Record<string, string> = {
  CANCELADA: 'Você cancelou a conexão. Nada foi alterado.',
  RECUSADA: 'O provedor recusou a conexão. Tente de novo; se repetir, fale com o administrador.',
  AUTORIZACAO_INVALIDA: 'O link de conexão venceu ou já foi usado. Clique em Conectar de novo.',
  NAO_CONFIGURADA: 'Esta agenda ainda não está configurada. Peça ao administrador para ligar em Configurações > Integrações.',
  RECONECTAR: 'O provedor não aceitou o acesso. Clique em Conectar de novo.',
  INDISPONIVEL: 'O provedor não respondeu agora. Tente de novo em instantes.',
};

/** Agenda da pessoa logada (Service Manager): conexões com Google e Outlook e os eventos. */
@Injectable({ providedIn: 'root' })
export class AgendaApi {
  private readonly http = inject(HttpClient);

  conexoes(): Observable<{ provedores: ProvedorNaAgenda[] }> {
    return this.http.get<{ provedores: ProvedorNaAgenda[] }>('/api/v1/agenda/conexoes');
  }

  /** Devolve o endereço do Google ou da Microsoft para onde o navegador vai. */
  conectar(provedor: ProvedorDeAgenda): Observable<{ url: string }> {
    return this.http.post<{ url: string }>(`/api/v1/agenda/conexoes/${provedor.toLowerCase()}`, null);
  }

  desconectar(provedor: ProvedorDeAgenda): Observable<void> {
    return this.http.delete<void>(`/api/v1/agenda/conexoes/${provedor.toLowerCase()}`);
  }

  eventos(de: Date, ate: Date): Observable<ConsultaDeAgenda> {
    const params = new HttpParams().set('de', de.toISOString()).set('ate', ate.toISOString());
    return this.http.get<ConsultaDeAgenda>('/api/v1/agenda/eventos', { params });
  }
}

/** Segunda-feira 00:00 (no fuso do navegador) da semana de {@code d}. */
export function inicioDaSemana(d: Date): Date {
  const r = new Date(d.getFullYear(), d.getMonth(), d.getDate());
  r.setDate(r.getDate() - ((r.getDay() + 6) % 7));
  return r;
}

export function somarDias(d: Date, dias: number): Date {
  const r = new Date(d);
  r.setDate(r.getDate() + dias);
  return r;
}

export interface DiaDaAgenda {
  data: Date;
  eventos: EventoDeAgenda[];
}

/**
 * Os 7 dias da semana que começa em {@code segunda}, cada um com os eventos que o tocam. Evento de vários dias aparece
 * em cada dia; o fim é exclusivo (dia inteiro em 14/12 vai até 15/12 00:00 e só aparece em 14/12).
 */
export function diasDaSemana(segunda: Date, eventos: EventoDeAgenda[]): DiaDaAgenda[] {
  return Array.from({ length: 7 }, (_, i) => {
    const inicio = somarDias(segunda, i);
    const fim = somarDias(segunda, i + 1);
    return {
      data: inicio,
      eventos: eventos
        .filter((e) => new Date(e.inicio) < fim && new Date(e.fim) > inicio)
        .sort((a, b) => Number(b.diaInteiro) - Number(a.diaInteiro) || a.inicio.localeCompare(b.inicio)),
    };
  });
}
