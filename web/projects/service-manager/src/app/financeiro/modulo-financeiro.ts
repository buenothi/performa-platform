import { ChangeDetectionStrategy, Component } from '@angular/core';
import { MatTabsModule } from '@angular/material/tabs';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Icone, TopoFixo } from '@performa/shared';

interface Aba {
  rotulo: string;
  rota: string;
}

/**
 * Módulo Financeiro: a escrituração da Performa. Cada aba é uma rota: visão geral (adimplência), receitas
 * (cobranças dos contratos), notas fiscais, despesas, ativo, passivo, lançamentos, relatórios, plano de contas e fechamento.
 */
@Component({
  selector: 'app-modulo-financeiro',
  imports: [TopoFixo, Icone, RouterLink, RouterLinkActive, RouterOutlet, MatTabsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div pfTopoFixo>
      <h1><pf-icone nome="financeiro" />Financeiro</h1>
      <nav mat-tab-nav-bar mat-stretch-tabs="false" mat-align-tabs="start" [tabPanel]="painel"
           aria-label="Seções do financeiro" class="abas">
        @for (a of abas; track a.rota) {
          <a mat-tab-link [routerLink]="a.rota" routerLinkActive #rla="routerLinkActive"
             [routerLinkActiveOptions]="soOCaminho" [active]="rla.isActive">{{ a.rotulo }}</a>
        }
      </nav>
    </div>
    <mat-tab-nav-panel #painel><router-outlet /></mat-tab-nav-panel>
  `,
  styles: `
    h1 { margin-bottom: 8px; }
    .abas { margin-bottom: 20px; background: transparent; }
    /* Folga para o rótulo dos campos contornados não encostar no topo fixo. */
    mat-tab-nav-panel { display: block; padding-top: 8px; }
  `,
})
export class ModuloFinanceiro {
  protected readonly abas: Aba[] = [
    { rotulo: 'Visão geral', rota: '/financeiro' },
    { rotulo: 'Receitas', rota: '/financeiro/receitas' },
    { rotulo: 'Notas fiscais', rota: '/financeiro/notas-fiscais' },
    { rotulo: 'Despesas', rota: '/financeiro/despesas' },
    { rotulo: 'Ativo', rota: '/financeiro/ativo' },
    { rotulo: 'Passivo', rota: '/financeiro/passivo' },
    { rotulo: 'Lançamentos', rota: '/financeiro/lancamentos' },
    { rotulo: 'Relatórios', rota: '/financeiro/relatorios' },
    { rotulo: 'Plano de contas', rota: '/financeiro/plano-de-contas' },
    { rotulo: 'Fechamento', rota: '/financeiro/fechamento' },
  ];
  protected readonly soOCaminho = {
    paths: 'exact',
    queryParams: 'ignored',
    matrixParams: 'ignored',
    fragment: 'ignored',
  } as const;
}
