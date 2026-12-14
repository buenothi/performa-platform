import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';

/** Pessoa do time Performa, no formato enxuto que todo o time pode ler (Auth Server, /api/v1/usuarios/time). */
export interface PessoaDoTime {
  id: string;
  nome: string;
  ativo: boolean;
}

/**
 * Nomes das pessoas do time, para mostrar e escolher o responsável de uma empresa. Carrega uma vez por sessão; se a
 * lista não vier (Auth Server fora do ar), as telas mostram "Responsável definido" em vez do nome.
 */
@Injectable({ providedIn: 'root' })
export class TimeApi {
  private readonly http = inject(HttpClient);
  private readonly pessoasCarregadas = signal<PessoaDoTime[] | null>(null);
  private pedido = false;

  /** Todas as pessoas (inclusive desativadas, para ainda dar nome a quem cuidava de uma empresa). */
  readonly pessoas = computed(() => {
    this.carregar();
    return this.pessoasCarregadas() ?? [];
  });

  /** Só quem pode receber uma empresa nova. */
  readonly ativas = computed(() => this.pessoas().filter((p) => p.ativo));

  private readonly porId = computed(() => new Map(this.pessoas().map((p) => [p.id, p.nome])));

  nome(id: string | null | undefined): string | null {
    if (!id) return null;
    return this.porId().get(id) ?? 'Responsável definido';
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
