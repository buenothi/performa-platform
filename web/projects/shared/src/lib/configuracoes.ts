import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Situação do usuário do time: convite pendente até a pessoa criar a senha pelo link. */
export type SituacaoUsuario = 'ATIVO' | 'CONVITE_PENDENTE' | 'DESATIVADO';

export const SITUACAO_USUARIO: Record<SituacaoUsuario, string> = {
  ATIVO: 'Ativo',
  CONVITE_PENDENTE: 'Convite pendente',
  DESATIVADO: 'Desativado',
};

export const ROTULO_PAPEL_TIME: Record<string, string> = {
  PERFORMA_ADMIN: 'Administrador',
  PERFORMA_COMERCIAL: 'Comercial',
  PERFORMA_FINANCEIRO: 'Financeiro',
  PERFORMA_JURIDICO: 'Jurídico',
  PERFORMA_TECNICO: 'Técnico',
};

export interface UsuarioDoTime {
  id: string;
  nome: string;
  email: string;
  papeis: string[];
  situacao: SituacaoUsuario;
  ultimoAcessoEm: string | null;
  criadoEm: string;
  conviteExpiraEm: string | null;
}

export interface PapelDoTime {
  codigo: string;
  descricao: string;
}

/** Link para a pessoa criar a própria senha. Só aparece na resposta que o gerou. */
export interface Convite {
  url: string;
  expiraEm: string;
}

export interface UsuarioComConvite {
  usuario: UsuarioDoTime;
  convite: Convite;
}

/** Usuários do time Performa. Moram no Auth Server; o BFF encaminha /api/v1/usuarios para lá. */
@Injectable({ providedIn: 'root' })
export class UsuariosApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/usuarios';

  listar(): Observable<UsuarioDoTime[]> {
    return this.http.get<UsuarioDoTime[]>(this.base);
  }

  papeis(): Observable<PapelDoTime[]> {
    return this.http.get<PapelDoTime[]>(`${this.base}/papeis`);
  }

  criar(dados: { nome: string; email: string; papeis: string[] }): Observable<UsuarioComConvite> {
    return this.http.post<UsuarioComConvite>(this.base, dados);
  }

  atualizar(id: string, dados: { nome: string; papeis: string[] }): Observable<UsuarioDoTime> {
    return this.http.put<UsuarioDoTime>(`${this.base}/${id}`, dados);
  }

  desativar(id: string): Observable<UsuarioDoTime> {
    return this.http.post<UsuarioDoTime>(`${this.base}/${id}/acoes/desativar`, null);
  }

  reativar(id: string): Observable<UsuarioDoTime> {
    return this.http.post<UsuarioDoTime>(`${this.base}/${id}/acoes/reativar`, null);
  }

  gerarConvite(id: string): Observable<UsuarioComConvite> {
    return this.http.post<UsuarioComConvite>(`${this.base}/${id}/acoes/gerar-convite`, null);
  }
}

/** A Performa como contratada nos contratos. {@code salvo=false}: ainda vale o que veio do .env do servidor. */
export interface DadosDaPerforma {
  razaoSocial: string | null;
  nomeFantasia: string | null;
  cnpj: string | null;
  endereco: string | null;
  email: string | null;
  telefone: string | null;
  site: string | null;
  versao: number;
  salvo: boolean;
  atualizadoEm: string | null;
  atualizadoPor: string | null;
}

export type EdicaoDadosDaPerforma = Omit<DadosDaPerforma, 'versao' | 'salvo' | 'atualizadoEm' | 'atualizadoPor'>;

/** Ajustes centralizados (Core API). */
@Injectable({ providedIn: 'root' })
export class ConfiguracoesApi {
  private readonly http = inject(HttpClient);

  dadosDaPerforma(): Observable<DadosDaPerforma> {
    return this.http.get<DadosDaPerforma>('/api/v1/configuracoes/dados-da-performa');
  }

  salvarDadosDaPerforma(versao: number, dados: EdicaoDadosDaPerforma): Observable<DadosDaPerforma> {
    return this.http.put<DadosDaPerforma>('/api/v1/configuracoes/dados-da-performa', dados, {
      headers: new HttpHeaders({ 'If-Match': `"${versao}"` }),
    });
  }
}
