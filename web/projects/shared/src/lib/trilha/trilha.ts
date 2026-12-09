import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { Params, RouterLink } from '@angular/router';

export interface ItemDaTrilha {
  rotulo: string;
  /** Sem rota: é a página atual (sempre o último item). */
  rota?: string | unknown[];
  queryParams?: Params;
}

/**
 * Trilha "você está em" das duas faces: {@code <pf-trilha [itens]="[{ rotulo: 'Empresas', rota: '/empresas' }, { rotulo: nome }]" />}.
 * Lista ordenada dentro de um nav, separador por CSS e aria-current no último item, para o leitor de tela anunciar.
 */
@Component({
  selector: 'pf-trilha',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nav aria-label="Você está em">
      <ol>
        @for (item of itens(); track $index; let ultimo = $last) {
          <li>
            @if (item.rota && !ultimo) {
              <a [routerLink]="item.rota" [queryParams]="item.queryParams">{{ item.rotulo }}</a>
            } @else {
              <span [attr.aria-current]="ultimo ? 'page' : null">{{ item.rotulo }}</span>
            }
          </li>
        }
      </ol>
    </nav>
  `,
  styles: `
    :host { display: block; margin: 0 0 8px; }
    ol { list-style: none; margin: 0; padding: 0; display: flex; flex-wrap: wrap; align-items: center; font-size: .875rem; color: var(--ink-2); }
    li { display: inline-flex; align-items: center; min-width: 0; }
    li + li::before { content: '/'; margin: 0 8px; color: var(--ink-2); }
    a { color: var(--ink-2); text-decoration: underline; text-underline-offset: 2px; border-radius: 4px; }
    a:hover { color: var(--brand-dark); }
    [aria-current] { color: var(--ink); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 60ch; }
  `,
})
export class Trilha {
  readonly itens = input.required<ItemDaTrilha[]>();
}
