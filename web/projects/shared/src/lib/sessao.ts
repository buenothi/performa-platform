import { HttpClient, HttpResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export type TipoTenant = 'OPERADOR' | 'CLIENTE';

/** Resposta de {@code GET /api/v1/me}. */
export interface Me {
  usuarioId: string;
  /** Nome e e-mail vêm do token; podem faltar em sessões antigas. */
  nome?: string | null;
  email?: string | null;
  tenantId: string;
  tenantType: TipoTenant;
  papeis: string[];
  permissoes: string[];
}

/** Endereço que inicia o login no BFF (que leva ao Auth Server). */
export const URL_LOGIN = '/oauth2/authorization/performa';

/**
 * Sessão do usuário. Os tokens ficam no BFF; o navegador só tem o cookie de sessão,
 * então "estar logado" é o BFF responder {@code /api/v1/me}.
 */
@Injectable({ providedIn: 'root' })
export class Sessao {
  private readonly http = inject(HttpClient);
  private readonly atual = signal<Me | null>(null);

  readonly me = this.atual.asReadonly();
  readonly autenticado = computed(() => this.atual() !== null);

  async carregar(): Promise<Me> {
    const me = await firstValueFrom(this.http.get<Me>('/api/v1/me'));
    this.atual.set(me);
    return me;
  }

  pode(permissao: string): boolean {
    return this.atual()?.permissoes.includes(permissao) ?? false;
  }

  /** Encerra a sessão no BFF e navega até o end-session do Auth Server. */
  async sair(): Promise<void> {
    const resposta: HttpResponse<unknown> = await firstValueFrom(
      this.http.post('/logout', null, { observe: 'response', responseType: 'text' }),
    );
    window.location.assign(resposta.headers.get('Location') ?? '/');
  }
}
