import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatDialog } from '@angular/material/dialog';
import { MatTableModule } from '@angular/material/table';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import {
  ContratoResumo,
  ContratosApi,
  Sessao,
  STATUS_CONTRATO,
  StatusContrato,
  classeDoStatus,
  formatarMoeda,
  opcoes,
} from '@performa/shared';

import { DialogoNovoContrato } from './dialogo-novo-contrato';

/** Todos os contratos, com filtro por status. Novo contrato pede a empresa num diálogo (ou começa pela ficha). */
@Component({
  selector: 'app-lista-contratos',
  imports: [DatePipe, RouterLink, MatButtonModule, MatChipsModule, MatTableModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="barra">
      <mat-chip-listbox aria-label="Filtrar por status" [value]="status() ?? 'TODOS'" (change)="filtrar($event.value)">
        <mat-chip-option value="TODOS">Todos</mat-chip-option>
        @for (s of todos; track s[0]) { <mat-chip-option [value]="s[0]">{{ s[1] }}</mat-chip-option> }
      </mat-chip-listbox>
      @if (sessao.pode('contratos:editar')) {
        <button mat-flat-button type="button" (click)="novo()">Novo contrato</button>
      }
    </div>

    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando contratos"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar os contratos.</p> }
      @default {
        @if (contratos().length === 0) {
          <div class="cartao vazio"><p>{{ status() ? 'Nenhum contrato com esse status.' : 'Nenhum contrato ainda.' }}</p></div>
        } @else {
          <div class="cartao tabela">
            <table mat-table [dataSource]="contratos()">
              <caption class="sr">Contratos</caption>
              <ng-container matColumnDef="numero">
                <th mat-header-cell *matHeaderCellDef scope="col">Número</th>
                <td mat-cell *matCellDef="let c"><a class="nome" [routerLink]="['/contratos', c.id]" [queryParams]="{ empresaId: c.empresaId }">{{ c.numero }}</a></td>
              </ng-container>
              <ng-container matColumnDef="empresa">
                <th mat-header-cell *matHeaderCellDef scope="col">Empresa</th>
                <td mat-cell *matCellDef="let c">{{ c.empresa ?? '—' }}</td>
              </ng-container>
              <ng-container matColumnDef="status">
                <th mat-header-cell *matHeaderCellDef scope="col">Status</th>
                <td mat-cell *matCellDef="let c"><span [class]="'badge ' + classe(c.status)">{{ rotulo[c.status] }}</span></td>
              </ng-container>
              <ng-container matColumnDef="vigencia">
                <th mat-header-cell *matHeaderCellDef scope="col">Início</th>
                <td mat-cell *matCellDef="let c">{{ c.vigenciaInicio ? (c.vigenciaInicio | date: 'dd/MM/yyyy') : '—' }}</td>
              </ng-container>
              <ng-container matColumnDef="mensal">
                <th mat-header-cell *matHeaderCellDef scope="col" class="numero">Mensal</th>
                <td mat-cell *matCellDef="let c" class="numero">{{ moeda(c.valorMensalTotal) }}</td>
              </ng-container>
              <ng-container matColumnDef="atualizado">
                <th mat-header-cell *matHeaderCellDef scope="col">Atualizado</th>
                <td mat-cell *matCellDef="let c">{{ c.atualizadoEm | date: 'dd/MM/yyyy' }}</td>
              </ng-container>
              <tr mat-header-row *matHeaderRowDef="colunas"></tr>
              <tr mat-row *matRowDef="let c; columns: colunas" class="linha" (click)="abrir(c)"></tr>
            </table>
          </div>
        }
      }
    }
  `,
  styles: `
    .barra { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; margin-bottom: 16px; }
    .vazio { text-align: center; color: var(--ink-2); }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; }
    .linha { cursor: pointer; }
    .linha:hover { background: var(--bg-alt); }
    .nome { color: var(--ink); font-weight: 600; text-decoration: none; white-space: nowrap; }
    .numero { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
  `,
})
export class ListaContratos {
  private readonly api = inject(ContratosApi);
  private readonly router = inject(Router);
  private readonly dialogo = inject(MatDialog);
  protected readonly sessao = inject(Sessao);
  protected readonly contratos = signal<ContratoResumo[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  /** Filtro na URL (?status=...), para voltar do contrato com a lista como estava. */
  protected readonly status = signal<StatusContrato | null>(
    (inject(ActivatedRoute).snapshot.queryParamMap.get('status') as StatusContrato | null) || null,
  );
  protected readonly todos = opcoes(STATUS_CONTRATO);
  protected readonly rotulo: Record<string, string> = STATUS_CONTRATO;
  protected readonly classe = classeDoStatus;
  protected readonly moeda = formatarMoeda;
  protected readonly colunas = ['numero', 'empresa', 'status', 'vigencia', 'mensal', 'atualizado'];

  constructor() {
    this.carregar();
  }

  protected filtrar(s: StatusContrato | 'TODOS' | null | undefined): void {
    this.status.set(!s || s === 'TODOS' ? null : s);
    this.router.navigate([], { queryParams: { status: this.status() }, replaceUrl: true });
    this.carregar();
  }

  /** Escolhe a empresa num diálogo e segue para o contrato novo, como pela ficha. */
  protected novo(): void {
    this.dialogo
      .open<DialogoNovoContrato, void, string>(DialogoNovoContrato, { autoFocus: 'dialog', width: '520px', maxWidth: '95vw' })
      .afterClosed()
      .subscribe((empresaId) => {
        if (empresaId) this.router.navigate(['/contratos/novo'], { queryParams: { empresaId } });
      });
  }

  protected abrir(c: ContratoResumo): void {
    this.router.navigate(['/contratos', c.id], { queryParams: { empresaId: c.empresaId } });
  }

  private carregar(): void {
    this.estado.set('carregando');
    this.api.todos(this.status()).subscribe({
      next: (l) => {
        this.contratos.set(l);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
