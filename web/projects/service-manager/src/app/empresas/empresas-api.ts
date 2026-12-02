import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export type Segmento = 'ADVOCACIA' | 'CLINICA' | 'CORRETORA' | 'OUTRO';
export type Estagio = 'LEAD' | 'DIAGNOSTICO' | 'PROPOSTA' | 'ONBOARDING' | 'ATIVO' | 'SUSPENSO' | 'ENCERRADO';

export interface Empresa {
  id: string;
  tipoPessoa: 'PJ' | 'PF';
  documento: string;
  razaoSocial: string;
  nomeFantasia: string | null;
  segmento: Segmento | null;
  qtdUsuarios: number | null;
  estagio: Estagio;
  criadoEm: string;
  atualizadoEm: string;
  versao: number;
}

export interface NovaEmpresaRequest {
  documento: string;
  razaoSocial: string;
  nomeFantasia?: string | null;
  segmento?: Segmento | null;
  qtdUsuarios?: number | null;
}

export const SEGMENTOS: Record<Segmento, string> = {
  ADVOCACIA: 'Advocacia',
  CLINICA: 'Clínica',
  CORRETORA: 'Corretora',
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

@Injectable({ providedIn: 'root' })
export class EmpresasApi {
  private readonly http = inject(HttpClient);

  listar(estagio?: Estagio): Observable<Empresa[]> {
    const params = estagio ? new HttpParams().set('estagio', estagio) : undefined;
    return this.http.get<Empresa[]>('/api/v1/empresas', { params });
  }

  criar(empresa: NovaEmpresaRequest): Observable<Empresa> {
    return this.http.post<Empresa>('/api/v1/empresas', empresa);
  }
}
