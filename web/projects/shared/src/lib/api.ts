import { HttpClient, HttpErrorResponse, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  Contato,
  DadosCadastrais,
  DadosCep,
  DadosCnpj,
  DadosContato,
  Empresa,
  Estagio,
  EventoHistorico,
  NovaEmpresa,
} from './modelo';

/** If-Match a partir da versão que veio no corpo (o ETag da API é a versão entre aspas). */
function versao(v: number): { headers: HttpHeaders } {
  return { headers: new HttpHeaders({ 'If-Match': `"${v}"` }) };
}

/** Empresas pela visão do time Performa (Service Manager). */
@Injectable({ providedIn: 'root' })
export class EmpresasApi {
  private readonly http = inject(HttpClient);

  listar(filtro: { estagio?: Estagio | null; busca?: string | null } = {}): Observable<Empresa[]> {
    let params = new HttpParams().set('limite', 200);
    if (filtro.estagio) params = params.set('estagio', filtro.estagio);
    if (filtro.busca?.trim()) params = params.set('busca', filtro.busca.trim());
    return this.http.get<Empresa[]>('/api/v1/empresas', { params });
  }

  buscar(id: string): Observable<Empresa> {
    return this.http.get<Empresa>(`/api/v1/empresas/${id}`);
  }

  criar(empresa: NovaEmpresa): Observable<Empresa> {
    return this.http.post<Empresa>('/api/v1/empresas', empresa);
  }

  atualizar(id: string, v: number, dados: DadosCadastrais): Observable<Empresa> {
    return this.http.put<Empresa>(`/api/v1/empresas/${id}`, dados, versao(v));
  }

  mudarEstagio(id: string, v: number, estagio: Estagio, motivo?: string): Observable<Empresa> {
    return this.http.post<Empresa>(`/api/v1/empresas/${id}/acoes/mudar-estagio`, { estagio, motivo: motivo ?? null }, versao(v));
  }

  definirResponsavel(id: string, v: number, responsavelId: string | null): Observable<Empresa> {
    return this.http.put<Empresa>(`/api/v1/empresas/${id}/responsavel`, { responsavelId }, versao(v));
  }

  historico(id: string): Observable<EventoHistorico[]> {
    return this.http.get<EventoHistorico[]>(`/api/v1/empresas/${id}/historico`);
  }

  contatos(empresaId: string): ContatosApi {
    return new ContatosApi(this.http, `/api/v1/empresas/${empresaId}/contatos`);
  }
}

/** A empresa do usuário logado (Smart Cloud). */
@Injectable({ providedIn: 'root' })
export class MinhaEmpresaApi {
  private readonly http = inject(HttpClient);

  buscar(): Observable<Empresa> {
    return this.http.get<Empresa>('/api/v1/minha-empresa');
  }

  atualizar(v: number, dados: DadosCadastrais): Observable<Empresa> {
    return this.http.put<Empresa>('/api/v1/minha-empresa', dados, versao(v));
  }

  readonly contatos = new ContatosApi(inject(HttpClient), '/api/v1/minha-empresa/contatos');
}

/** Contatos de uma empresa; a base muda conforme a face (time ou cliente), o formato não. */
export class ContatosApi {
  constructor(
    private readonly http: HttpClient,
    private readonly base: string,
  ) {}

  listar(): Observable<Contato[]> {
    return this.http.get<Contato[]>(this.base);
  }

  criar(dados: DadosContato): Observable<Contato> {
    return this.http.post<Contato>(this.base, dados);
  }

  atualizar(c: Contato, dados: DadosContato): Observable<Contato> {
    return this.http.put<Contato>(`${this.base}/${c.id}`, dados, versao(c.versao));
  }

  remover(c: Contato): Observable<void> {
    return this.http.delete<void>(`${this.base}/${c.id}`);
  }
}

/** Consultas públicas para pré-preencher cadastro. CEP é liberado às duas faces; CNPJ (Receita), só ao time. */
@Injectable({ providedIn: 'root' })
export class ConsultasApi {
  private readonly http = inject(HttpClient);

  cnpj(cnpj: string): Observable<DadosCnpj> {
    return this.http.get<DadosCnpj>(`/api/v1/consultas/cnpj/${cnpj.replace(/\D/g, '')}`);
  }

  cep(cep: string): Observable<DadosCep> {
    return this.http.get<DadosCep>(`/api/v1/consultas/cep/${cep.replace(/\D/g, '')}`);
  }
}

/** O Core API responde Problem Details (RFC 9457) com o "detail" em português. */
export function mensagemDeErro(erro: unknown, padrao: string): string {
  if (erro instanceof HttpErrorResponse) {
    if (erro.status === 412) {
      return 'Alguém alterou este cadastro enquanto você editava. Recarregue a página e refaça a alteração.';
    }
    const detalhe = erro.error?.detail;
    if (typeof detalhe === 'string' && detalhe && erro.status < 500 && detalhe !== 'Failed to read request') {
      return detalhe;
    }
  }
  return padrao;
}
