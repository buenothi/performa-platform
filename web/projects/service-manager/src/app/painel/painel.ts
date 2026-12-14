import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatTabsModule } from '@angular/material/tabs';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { map } from 'rxjs';
import { Icone, Sessao, TopoFixo } from '@performa/shared';
import { HojeNoPainel } from './hoje';
import { NumerosDoPainelTela } from './numeros';

/**
 * Início do Service Manager, em duas abas: Hoje (o que precisa de alguém agora) e Números (como a operação vai).
 * A aba fica na URL (?aba=numeros) para o link poder ser compartilhado.
 */
@Component({
  selector: 'app-painel',
  imports: [TopoFixo, RouterLink, MatButtonModule, MatTabsModule, Icone, HojeNoPainel, NumerosDoPainelTela],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div pfTopoFixo>
    <div class="cabecalho">
      <h1><pf-icone nome="inicio" />Início</h1>
      @if (sessao.pode('clientes:criar')) {
        <a mat-flat-button routerLink="/empresas/nova">Nova empresa</a>
      }
    </div>
    <nav mat-tab-nav-bar mat-stretch-tabs="false" mat-align-tabs="start" [tabPanel]="conteudo" aria-label="Abas do início" class="abas">
      <a mat-tab-link routerLink="/" [queryParams]="{}" [active]="!numeros()">Hoje</a>
      <a mat-tab-link routerLink="/" [queryParams]="{ aba: 'numeros' }" [active]="numeros()">Números</a>
    </nav>
    </div>
    <mat-tab-nav-panel #conteudo>
      @if (numeros()) { <app-numeros-do-painel /> } @else { <app-hoje-no-painel /> }
    </mat-tab-nav-panel>
  `,
  styles: `
    .cabecalho { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; }
    .cabecalho h1 { margin: 0; }
    .abas { margin: 8px 0 20px; background: transparent; }
  `,
})
export class PainelDoTime {
  protected readonly sessao = inject(Sessao);
  private readonly aba = toSignal(inject(ActivatedRoute).queryParamMap.pipe(map((q) => q.get('aba'))), { initialValue: null });
  protected readonly numeros = computed(() => this.aba() === 'numeros');
}
