import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';

/**
 * Pessoa do time Performa, no formato enxuto que todo o time pode ler (Auth Server, GET /api/v1/usuarios/time, que
 * vem com o módulo Vendas). A lista traz só quem está ativo ou com convite pendente.
 */
export interface PessoaDoTime {
  id: string;
  nome: string;
}

/**
 * Nomes das pessoas do time, para mostrar e escolher o responsável de uma empresa. Carrega uma vez por sessão; se a
 * lista não vier (Auth Server fora do ar), as telas mostram "Pessoa fora do time" em vez do nome.
 */
@Injectable({ providedIn: 'root' })
export class TimeApi {
  private readonly http = inject(HttpClient);
  private readonly pessoasCarregadas = signal<PessoaDoTime[] | null>(null);
  private pedido = false;

  /** Quem pode cuidar de uma empresa. */
  readonly ativas = computed(() => {
    this.carregar();
    return this.pessoasCarregadas() ?? [];
  });
  private readonly pessoas = this.ativas;

  private readonly porId = computed(() => new Map(this.pessoas().map((p) => [p.id, p.nome])));

  nome(id: string | null | undefined): string | null {
    if (!id) return null;
    // Quem saiu do time (desativado) não vem na lista.
    return this.porId().get(id) ?? 'Pessoa fora do time';
  }

  private carregar(): void {
    if (this.pedido) return;
    this.pedido = true;
    this.http.get<PessoaDoTime[]>('/api/v1/usuarios/time').subscribe({
      next: (lista) => this.pessoasCarregadas.set(lista),
      error: () => this.pessoasCarregadas.set([]),
    });
  }
}
