import { BreakpointObserver } from '@angular/cdk/layout';
import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatListModule } from '@angular/material/list';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { map } from 'rxjs';
import { Sessao } from '../sessao';

export interface ItemMenu {
  rotulo: string;
  rota: string;
}

/**
 * Moldura comum às duas faces. {@code lateral}: menu à esquerda, para o Service Manager (desktop-first).
 * {@code topo}: barra simples no topo, para o Smart Cloud (mobile-first).
 */
@Component({
  selector: 'pf-shell',
  imports: [NgTemplateOutlet, RouterLink, RouterLinkActive, MatButtonModule, MatListModule, MatSidenavModule, MatToolbarModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <a class="pular" href="#conteudo">Pular para o conteúdo</a>
    @if (layout() === 'lateral') {
      <mat-sidenav-container class="moldura">
        <mat-sidenav #lateral [mode]="largo() ? 'side' : 'over'" [opened]="largo()" class="lateral">
          <p class="produto"><span class="marca">Performa</span> {{ produto() }}</p>
          <nav aria-label="Principal">
            <mat-nav-list>
              @for (item of menu(); track item.rota) {
                <a mat-list-item [routerLink]="item.rota" routerLinkActive #ativo="routerLinkActive"
                   [activated]="ativo.isActive" (click)="largo() || lateral.close()">{{ item.rotulo }}</a>
              }
            </mat-nav-list>
          </nav>
          <button mat-stroked-button type="button" class="sair" (click)="sessao.sair()">Sair</button>
        </mat-sidenav>
        <mat-sidenav-content>
          @if (!largo()) {
            <mat-toolbar class="barra">
              <button mat-icon-button type="button" (click)="lateral.toggle()" aria-label="Abrir menu">
                <svg viewBox="0 0 24 24" width="24" height="24" aria-hidden="true"><path fill="currentColor" d="M3 6h18v2H3zm0 5h18v2H3zm0 5h18v2H3z"/></svg>
              </button>
              <span class="produto"><span class="marca">Performa</span> {{ produto() }}</span>
            </mat-toolbar>
          }
          <main id="conteudo" tabindex="-1"><ng-container *ngTemplateOutlet="conteudo" /></main>
        </mat-sidenav-content>
      </mat-sidenav-container>
    } @else {
      <mat-toolbar class="barra topo">
        <span class="produto"><span class="marca">Performa</span> {{ produto() }}</span>
        <nav aria-label="Principal">
          @for (item of menu(); track item.rota) {
            <a mat-button [routerLink]="item.rota" routerLinkActive="ativo"
               [routerLinkActiveOptions]="{ exact: item.rota === '/' }">{{ item.rotulo }}</a>
          }
        </nav>
        <button mat-stroked-button type="button" (click)="sessao.sair()">Sair</button>
      </mat-toolbar>
      <main id="conteudo" tabindex="-1" class="estreito"><ng-container *ngTemplateOutlet="conteudo" /></main>
    }
    <ng-template #conteudo><ng-content /></ng-template>
  `,
  styles: `
    :host { display: block; min-height: 100vh; background: var(--bg-alt); }
    .pular { position: absolute; left: -999px; }
    .pular:focus { left: 16px; top: 8px; background: #fff; padding: 8px 12px; border-radius: 8px; z-index: 10; }
    .moldura { min-height: 100vh; background: var(--bg-alt); }
    .lateral { width: 232px; padding: 16px 8px; border-right: 1px solid var(--line); background: #fff; display: flex; }
    .lateral ::ng-deep .mat-drawer-inner-container { display: flex; flex-direction: column; }
    .lateral nav { flex: 1; }
    .produto { margin: 0 12px 16px; font-weight: 600; font-size: 1rem; }
    .barra .produto { margin: 0 8px; }
    .marca { color: var(--brand-dark); font-weight: 700; }
    .sair { margin: 16px 12px 0; }
    .barra { position: sticky; top: 0; z-index: 2; background: #fff; border-bottom: 1px solid var(--line); }
    .topo { gap: 8px; flex-wrap: wrap; height: auto; min-height: 64px; }
    .topo nav { flex: 1; display: flex; gap: 4px; overflow-x: auto; }
    .topo .produto { flex: 1; }
    @media (max-width: 640px) {
      .topo { padding-top: 8px; padding-bottom: 4px; }
      .topo nav { order: 3; flex-basis: 100%; }
    }
    .topo nav a.ativo { background: var(--bg-alt); }
    main { max-width: 1200px; margin: 0 auto; padding: 24px; }
    main.estreito { max-width: 880px; padding: 16px; }
    main:focus { outline: none; }
  `,
  host: { '[attr.data-layout]': 'layout()' },
})
export class Shell {
  readonly produto = input.required<string>();
  readonly menu = input<ItemMenu[]>([]);
  readonly layout = input<'lateral' | 'topo'>('lateral');
  protected readonly sessao = inject(Sessao);
  private readonly telaLarga = toSignal(
    inject(BreakpointObserver)
      .observe('(min-width: 960px)')
      .pipe(map((r) => r.matches)),
    { initialValue: true },
  );
  protected readonly largo = computed(() => this.telaLarga());
}
