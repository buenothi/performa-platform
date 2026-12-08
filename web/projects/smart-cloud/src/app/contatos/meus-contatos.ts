import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { AcoesDeContato, Contato, ListaContatos, MinhaEmpresaApi, Sessao, Icone } from '@performa/shared';

@Component({
  selector: 'app-meus-contatos',
  imports: [Icone, MatButtonModule, ListaContatos],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="cabecalho">
      <h1><pf-icone nome="contatos" />Contatos</h1>
      @if (podeEditar() && (contatos()?.length ?? 0) > 0) {
        <button mat-flat-button type="button" (click)="novo()">Novo contato</button>
      }
    </div>
    <p class="ajuda">Quem a Performa deve procurar: o ponto focal, o financeiro, o técnico e quem assina o contrato.</p>
    @if (erro()) {
      <p class="alerta" role="alert">Não foi possível carregar os contatos. Tente de novo em instantes.</p>
    } @else if (contatos(); as lista) {
      <pf-lista-contatos [contatos]="lista" [podeEditar]="podeEditar()"
                         (novo)="novo()" (editar)="editar($event)" (remover)="remover($event)" />
    } @else {
      <div class="esqueleto" aria-busy="true" aria-label="Carregando contatos"></div>
    }
  `,
  styles: `
    .cabecalho { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; }
    .cabecalho h1 { margin: 0; }
    .ajuda { color: var(--ink-2); margin: 8px 0 16px; }
  `,
})
export class MeusContatos {
  private readonly api = inject(MinhaEmpresaApi);
  private readonly acoes = inject(AcoesDeContato);
  private readonly sessao = inject(Sessao);
  protected readonly contatos = signal<Contato[] | null>(null);
  protected readonly erro = signal(false);
  protected readonly podeEditar = computed(() => this.sessao.pode('minha-empresa:editar'));

  constructor() {
    this.carregar();
  }

  protected novo(): void {
    this.acoes.editar(this.api.contatos, null).subscribe(() => this.carregar());
  }

  protected editar(c: Contato): void {
    this.acoes.editar(this.api.contatos, c).subscribe(() => this.carregar());
  }

  protected remover(c: Contato): void {
    this.acoes.remover(this.api.contatos, c).subscribe((ok) => ok && this.carregar());
  }

  private carregar(): void {
    this.api.contatos.listar().subscribe({
      next: (l) => this.contatos.set(l),
      error: () => this.erro.set(true),
    });
  }
}
