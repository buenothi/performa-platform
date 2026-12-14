import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, InjectionToken, Signal, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Ramal de uma pessoa do time na central em nuvem. A senha nunca volta: só {@code temSenha}. */
export interface Ramal {
  usuarioId: string;
  numero: string;
  usuarioSip: string;
  nomeExibicao: string | null;
  ativo: boolean;
  temSenha: boolean;
  atualizadoEm: string;
  versao: number;
}

export interface RamaisDoTime {
  centralLigada: boolean;
  cofreDisponivel: boolean;
  ramais: Ramal[];
}

/** {@code senha} vazia mantém a gravada. */
export interface DadosDoRamal {
  numero: string;
  usuarioSip: string;
  nomeExibicao: string;
  ativo: boolean;
  senha: string;
}

/** O que o softphone precisa para registrar o ramal de quem está logado. Contém a senha SIP da própria pessoa. */
export interface LinhaTelefonica {
  servidorWss: string;
  dominioSip: string;
  prefixoExterno: string | null;
  servidoresIce: { urls: string; username: string | null; credential: string | null }[];
  ramal: string;
  usuarioSip: string;
  nomeExibicao: string | null;
  senha: string;
}

@Injectable({ providedIn: 'root' })
export class TelefoniaApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/telefonia';

  ramais(): Observable<RamaisDoTime> {
    return this.http.get<RamaisDoTime>(`${this.base}/ramais`);
  }

  /** {@code atual} null cria; senão altera aquela versão. */
  salvar(usuarioId: string, atual: Ramal | null, dados: DadosDoRamal): Observable<Ramal> {
    const headers = atual ? new HttpHeaders({ 'If-Match': `"${atual.versao}"` }) : undefined;
    return this.http.put<Ramal>(`${this.base}/ramais/${encodeURIComponent(usuarioId)}`, dados, { headers });
  }

  remover(usuarioId: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/ramais/${encodeURIComponent(usuarioId)}`);
  }

  minhaLinha(): Observable<LinhaTelefonica> {
    return this.http.get<LinhaTelefonica>(`${this.base}/minha-linha`);
  }
}

/**
 * Quem sabe ligar: o softphone do Service Manager se oferece por este token. Telas compartilhadas (ex.: contatos)
 * mostram "Ligar" quando ele existe e está pronto; no Smart Cloud não há discador e o telefone vira link tel:.
 */
export interface Discador {
  readonly pronto: Signal<boolean>;
  /** @param numero só dígitos, como guardado no cadastro (DDD + número) ou um ramal */
  ligar(numero: string, nome?: string | null, externo?: boolean): void;
}

export const DISCADOR = new InjectionToken<Discador>('DISCADOR');

/** Número de fora (DDD + número, 10 ou 11 dígitos) com o prefixo da central, se houver. Ramal vai como está. */
export function numeroParaDiscar(numero: string, prefixoExterno: string | null, externo: boolean): string {
  const digitos = numero.replace(/[^0-9*#+]/g, '');
  if (!externo || !prefixoExterno) return digitos;
  return prefixoExterno + digitos.replace(/^\+?55/, '');
}
