import { Injectable, computed, inject, signal } from '@angular/core';
import { PessoaDoTime, TimeApi } from './vendas';

/**
 * Nomes das pessoas do time, para mostrar e escolher o responsável de uma empresa. Carrega a lista uma vez por
 * sessão (GET /api/v1/usuarios/time, só quem está ativo ou com convite pendente); se ela não vier, as telas mostram
 * "Pessoa fora do time" em vez do nome.
 */
@Injectable({ providedIn: 'root' })
export class NomesDoTime {
  private readonly api = inject(TimeApi);
  private readonly carregadas = signal<PessoaDoTime[] | null>(null);
  private pedido = false;

  /** Quem pode cuidar de uma empresa. */
  readonly ativas = computed(() => {
    this.carregar();
    return this.carregadas() ?? [];
  });

  private readonly porId = computed(() => new Map(this.ativas().map((p) => [p.id, p.nome])));

  nome(id: string | null | undefined): string | null {
    if (!id) return null;
    // Quem saiu do time (desativado) não vem na lista.
    return this.porId().get(id) ?? 'Pessoa fora do time';
  }

  private carregar(): void {
    if (this.pedido) return;
    this.pedido = true;
    this.api.pessoas().subscribe({
      next: (lista) => this.carregadas.set(lista),
      error: () => this.carregadas.set([]),
    });
  }
}
