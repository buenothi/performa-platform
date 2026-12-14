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

/** Configurações > Acesso (Auth Server). Lista vazia: qualquer domínio. */
export interface RegrasDeAcesso {
  validadeConviteHoras: number;
  dominiosLiberados: string[];
  atualizadoEm: string | null;
}

/** Regras de acesso ficam junto dos usuários, no Auth Server. */
@Injectable({ providedIn: 'root' })
export class AcessoApi {
  private readonly http = inject(HttpClient);

  buscar(): Observable<RegrasDeAcesso> {
    return this.http.get<RegrasDeAcesso>('/api/v1/usuarios/regras-de-acesso');
  }

  salvar(regras: { validadeConviteHoras: number; dominiosLiberados: string[] }): Observable<RegrasDeAcesso> {
    return this.http.put<RegrasDeAcesso>('/api/v1/usuarios/regras-de-acesso', regras);
  }
}

export type CobrancaServico = 'MENSAL' | 'POR_USUARIO';

export const COBRANCA_SERVICO: Record<CobrancaServico, string> = {
  MENSAL: 'Valor fixo por mês',
  POR_USUARIO: 'Por usuário, por mês',
};

export interface ServicoDoCatalogo {
  id: string;
  codigo: string;
  nome: string;
  descricao: string | null;
  cobranca: CobrancaServico;
  valorMensal: number;
  valorImplantacao: number;
  ativo: boolean;
  ordem: number;
  atualizadoEm: string;
  versao: number;
}

export type DadosServico = Omit<ServicoDoCatalogo, 'id' | 'atualizadoEm' | 'versao'>;

/** Catálogo de serviços e preços (Core API). */
@Injectable({ providedIn: 'root' })
export class CatalogoApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/catalogo/servicos';

  listar(soAtivos = false): Observable<ServicoDoCatalogo[]> {
    return this.http.get<ServicoDoCatalogo[]>(this.base, { params: { ativos: soAtivos } });
  }

  criar(dados: DadosServico): Observable<ServicoDoCatalogo> {
    return this.http.post<ServicoDoCatalogo>(this.base, dados);
  }

  atualizar(s: ServicoDoCatalogo, dados: DadosServico): Observable<ServicoDoCatalogo> {
    return this.http.put<ServicoDoCatalogo>(`${this.base}/${s.id}`, dados, {
      headers: new HttpHeaders({ 'If-Match': `"${s.versao}"` }),
    });
  }
}

export interface CampoDeIntegracao {
  nome: string;
  rotulo: string;
  segredo: boolean;
  obrigatorio: boolean;
  dica: string | null;
  /** Só para parâmetro: segredos nunca voltam do servidor. */
  valor: string | null;
  preenchido: boolean;
  /** Últimos 4 caracteres do segredo gravado, para reconhecer qual chave está lá. */
  finalDoValor: string | null;
}

export interface Integracao {
  tipo: 'ASAAS' | 'CLICKSIGN' | 'WHATSAPP_OFICIAL' | 'EVOLUTION' | 'PABX' | 'ARMAZENAMENTO_S3' | 'GOOGLE_DRIVE' | 'DROPBOX';
  nome: string;
  descricao: string;
  ativa: boolean;
  ambiente: string;
  ambientes: string[];
  campos: CampoDeIntegracao[];
  configurada: boolean;
  atualizadoEm: string | null;
  versao: number;
}

export const ROTULO_AMBIENTE: Record<string, string> = { SANDBOX: 'Testes (sandbox)', PRODUCAO: 'Produção' };

/** Configurações > Integrações (Core API). */
@Injectable({ providedIn: 'root' })
export class IntegracoesApi {
  private readonly http = inject(HttpClient);

  listar(): Observable<{ cofreDisponivel: boolean; integracoes: Integracao[] }> {
    return this.http.get<{ cofreDisponivel: boolean; integracoes: Integracao[] }>('/api/v1/configuracoes/integracoes');
  }

  /** {@code segredos}: só os campos que mudam; texto vazio apaga. */
  salvar(
    i: Integracao,
    dados: { ativa: boolean; ambiente: string; parametros: Record<string, string>; segredos: Record<string, string> },
  ): Observable<Integracao> {
    return this.http.put<Integracao>(`/api/v1/configuracoes/integracoes/${i.tipo}`, dados, {
      headers: new HttpHeaders({ 'If-Match': `"${i.versao}"` }),
    });
  }
}

/** Onde os contratos e anexos ficam guardados. */
export type DestinoDeArquivos = 'BANCO' | 'S3' | 'GOOGLE_DRIVE' | 'DROPBOX';

export interface OpcaoDeDestino {
  destino: DestinoDeArquivos;
  nome: string;
  /** Integração com as credenciais (null no banco). */
  integracao: string | null;
  /** Integração ligada em Configurações > Integrações. */
  disponivel: boolean;
  arquivos: number;
}

export interface MigracaoDeArquivos {
  emAndamento: boolean;
  destino: DestinoDeArquivos | null;
  total: number;
  movidos: number;
  falhas: number;
  ultimaFalha: string | null;
  iniciadaEm: string | null;
  terminadaEm: string | null;
  iniciadaPor: string | null;
}

export interface Armazenamento {
  destino: DestinoDeArquivos;
  versao: number;
  atualizadoEm: string | null;
  atualizadoPor: string | null;
  destinos: OpcaoDeDestino[];
  /** Arquivos em outro destino, que a migração pode mover. */
  foraDoDestino: number;
  migracao: MigracaoDeArquivos;
}

/** Configurações > Armazenamento (Core API, módulo Arquivos). */
@Injectable({ providedIn: 'root' })
export class ArmazenamentoApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/configuracoes/armazenamento';

  buscar(): Observable<Armazenamento> {
    return this.http.get<Armazenamento>(this.base);
  }

  /** Testa o destino antes de trocar; responde 422 com o motivo se não der para gravar lá. */
  alterar(atual: Armazenamento, destino: DestinoDeArquivos): Observable<Armazenamento> {
    return this.http.put<Armazenamento>(this.base, { destino }, { headers: new HttpHeaders({ 'If-Match': `"${atual.versao}"` }) });
  }

  testar(destino: DestinoDeArquivos): Observable<void> {
    return this.http.post<void>(`${this.base}/testar`, { destino });
  }

  migrar(): Observable<MigracaoDeArquivos> {
    return this.http.post<MigracaoDeArquivos>(`${this.base}/migracao`, {});
  }
}
