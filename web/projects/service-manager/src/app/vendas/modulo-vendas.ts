import { ChangeDetectionStrategy, Component } from '@angular/core';
import { MatTabsModule } from '@angular/material/tabs';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Icone, TopoFixo } from '@performa/shared';

/**
 * Módulo Vendas: título e abas do funil, das tarefas e da captura. Cada aba é uma rota (/vendas, /vendas/tarefas e
 * /vendas/captura).
 */
@Component({
  selector: 'app-modulo-vendas',
  imports: [TopoFixo, Icone, RouterLink, RouterLinkActive, RouterOutlet, MatTabsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div pfTopoFixo>
    <h1><pf-icone nome="vendas" />Vendas</h1>
    <nav
      mat-tab-nav-bar
      mat-stretch-tabs="false"
      mat-align-tabs="start"
      [tabPanel]="painel"
      aria-label="Seções de vendas"
      class="abas"
    >
      <a
        mat-tab-link
        routerLink="/vendas"
        routerLinkActive
        #funil="routerLinkActive"
        [routerLinkActiveOptions]="soOCaminho"
        [active]="funil.isActive"
        >Funil</a
      >
      <a
        mat-tab-link
        routerLink="/vendas/tarefas"
        routerLinkActive
        #tarefas="routerLinkActive"
        [routerLinkActiveOptions]="soOCaminho"
        [active]="tarefas.isActive"
        >Tarefas</a
      >
      <a
        mat-tab-link
        routerLink="/vendas/captura"
        routerLinkActive
        #captura="routerLinkActive"
        [routerLinkActiveOptions]="soOCaminho"
        [active]="captura.isActive"
        >Captura</a
      >
    </nav>
    </div>
    <mat-tab-nav-panel #painel><router-outlet /></mat-tab-nav-panel>
  `,
  styles: `
    h1 {
      margin-bottom: 8px;
    }
    .abas {
      margin-bottom: 20px;
      background: transparent;
    }
  `,
})
export class ModuloVendas {
  /** As abas ficam ativas também com os filtros na URL. */
  protected readonly soOCaminho = {
    paths: 'exact',
    queryParams: 'ignored',
    matrixParams: 'ignored',
    fragment: 'ignored',
  } as const;
}
