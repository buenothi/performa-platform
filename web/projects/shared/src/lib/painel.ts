import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Estagio } from './modelo';

export type ComQuem = 'CLIENTE' | 'TIME';
export type ProximoPasso =
  | 'ACEITE_DO_CONTRATO'
  | 'INICIO_DA_VIGENCIA'
  | 'COMPLETAR_CADASTRO'
  | 'ENVIAR_CONTRATO'
  | 'CRIAR_CONTRATO'
  | 'AVANCAR_ESTAGIO';
export type IdDePendencia = 'sede' | 'usuarios' | 'focal' | 'signatario';

export interface EmpresaNoPainel {
  id: string;
  razaoSocial: string;
  nomeFantasia: string | null;
  estagio: Estagio;
  atualizadoEm: string;
  diasParada: number;
  pendencias: IdDePendencia[];
  comQuem: ComQuem;
  proximoPasso: ProximoPasso;
}

export interface Painel {
  geradoEm: string;
  porEstagio: Partial<Record<Estagio, number>>;
  porResponsavel: Partial<Record<ComQuem, number>>;
  empresas: EmpresaNoPainel[];
}

export const COM_QUEM: Record<ComQuem, string> = { CLIENTE: 'Com o cliente', TIME: 'Com o time' };

export const PROXIMOS_PASSOS: Record<ProximoPasso, string> = {
  ACEITE_DO_CONTRATO: 'Aceitar o contrato',
  INICIO_DA_VIGENCIA: 'Começar a vigência',
  COMPLETAR_CADASTRO: 'Completar o cadastro',
  ENVIAR_CONTRATO: 'Revisar e enviar o contrato',
  CRIAR_CONTRATO: 'Montar o contrato',
  AVANCAR_ESTAGIO: 'Avançar o estágio',
};

/** Rótulos curtos das pendências (as mesmas de pendenciasDoCadastro), para caber numa célula da tabela. */
export const PENDENCIAS: Record<IdDePendencia, string> = {
  sede: 'Sede',
  usuarios: 'Usuários',
  focal: 'Ponto focal',
  signatario: 'Signatário',
};

/** Painel inicial do time (Service Manager). */
@Injectable({ providedIn: 'root' })
export class PainelApi {
  private readonly http = inject(HttpClient);

  buscar(): Observable<Painel> {
    return this.http.get<Painel>('/api/v1/painel');
  }
}
