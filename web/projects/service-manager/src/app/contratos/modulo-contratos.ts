import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MatTabsModule } from '@angular/material/tabs';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Icone, Sessao, TopoFixo } from '@performa/shared';

/**
 * Módulo Contratos: título e abas comuns à lista de contratos e aos modelos de contrato.
 * Cada aba é uma rota filha (/contratos e /contratos/modelos), então o link de cada uma pode ser compartilhado.
 */
@Component({
  selector: 'app-modulo-contratos',
  imports: [TopoFixo, Icone, RouterLink, RouterLinkActive, RouterOutlet, MatTabsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div pfTopoFixo>
    <h1><pf-icone nome="contratos" />Contratos</h1>
    @if (sessao.pode('modelos:ler')) {
      <nav mat-tab-nav-bar mat-stretch-tabs="false" mat-align-tabs="start" [tabPanel]="painel" aria-label="Seções de contratos" class="abas">
        <a mat-tab-link routerLink="/contratos" routerLinkActive #lista="routerLinkActive"
           [routerLinkActiveOptions]="soOCaminho" [active]="lista.isActive">Contratos</a>
        <a mat-tab-link routerLink="/contratos/modelos" routerLinkActive #modelos="routerLinkActive"
           [active]="modelos.isActive">Modelos de contrato</a>
      </nav>
    }
    </div>
    <mat-tab-nav-panel #painel><router-outlet /></mat-tab-nav-panel>
  `,
  styles: `
    h1 { margin-bottom: 8px; }
    .abas { margin-bottom: 20px; background: transparent; }
  `,
})
export class ModuloContratos {
  protected readonly sessao = inject(Sessao);
  /** "Contratos" fica ativa também com o filtro de status na URL (?status=...). */
  protected readonly soOCaminho = { paths: 'exact', queryParams: 'ignored', matrixParams: 'ignored', fragment: 'ignored' } as const;
}
