import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { Sessao } from '../sessao';

export interface ItemMenu {
  rotulo: string;
  rota: string;
}

/** Moldura comum às duas faces: cabeçalho com a marca, menu e saída. */
@Component({
  selector: 'pf-shell',
  imports: [RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <a class="pular" href="#conteudo">Pular para o conteúdo</a>
    <header class="topo">
      <p class="produto"><span class="marca">Performa</span> {{ produto() }}</p>
      <nav aria-label="Principal">
        <ul>
          @for (item of menu(); track item.rota) {
            <li>
              <a [routerLink]="item.rota" routerLinkActive="ativo" [routerLinkActiveOptions]="{ exact: item.rota === '/' }">
                {{ item.rotulo }}
              </a>
            </li>
          }
        </ul>
      </nav>
      <button type="button" class="sair" (click)="sessao.sair()">Sair</button>
    </header>
    <main id="conteudo" tabindex="-1">
      <ng-content />
    </main>
  `,
  styles: `
    :host { display: block; min-height: 100vh; background: var(--bg-alt); }
    .pular { position: absolute; left: -999px; }
    .pular:focus { left: 16px; top: 8px; background: #fff; padding: 8px 12px; border-radius: 8px; z-index: 1; }
    .topo {
      display: flex; flex-wrap: wrap; align-items: center; gap: 8px 24px;
      padding: 12px 16px; background: #fff; border-bottom: 1px solid var(--line);
    }
    .produto { margin: 0; font-weight: 600; }
    .marca { color: var(--brand-dark); font-weight: 700; }
    nav { flex: 1; }
    ul { display: flex; gap: 4px; margin: 0; padding: 0; list-style: none; }
    nav a {
      display: inline-block; padding: 8px 12px; border-radius: 999px;
      color: var(--ink-2); text-decoration: none; font-weight: 600;
    }
    nav a.ativo { background: var(--bg-alt); color: var(--ink); }
    .sair {
      min-height: 40px; padding: 0 16px; border: 1px solid var(--line); border-radius: 999px;
      background: #fff; color: var(--ink); font: inherit; cursor: pointer;
    }
    main { max-width: 1100px; margin: 0 auto; padding: 24px 16px; }
    main:focus { outline: none; }
  `,
})
export class Shell {
  readonly produto = input.required<string>();
  readonly menu = input<ItemMenu[]>([]);
  protected readonly sessao = inject(Sessao);
}
