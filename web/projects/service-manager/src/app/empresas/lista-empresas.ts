import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSortModule, Sort } from '@angular/material/sort';
import { MatTableModule } from '@angular/material/table';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { BreakpointObserver } from '@angular/cdk/layout';
import { MatSelectModule } from '@angular/material/select';
import {
  ESTAGIOS,
  Empresa,
  EmpresasApi,
  Estagio,
  SEGMENTOS,
  Sessao,
  formatarDocumento,
  opcoes,
  Icone,
  TopoFixo,
} from '@performa/shared';
import { EMPTY, Subject, catchError, debounceTime, distinctUntilChanged, map, merge, startWith, switchMap, tap } from 'rxjs';

@Component({
  selector: 'app-lista-empresas',
  imports: [
    TopoFixo,
    Icone,
    DatePipe,
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatChipsModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatTableModule, MatSortModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div pfTopoFixo>
    <div class="cabecalho">
      <h1><pf-icone nome="empresa" />Empresas</h1>
      @if (sessao.pode('clientes:criar')) {
        <a mat-flat-button routerLink="/empresas/nova">Nova empresa</a>
      }
    </div>

    <div class="filtros">
      <mat-form-field class="busca">
        <mat-label>Buscar por nome ou CNPJ/CPF</mat-label>
        <input matInput type="search" [formControl]="busca" autocomplete="off" />
      </mat-form-field>
      @if (estreito()) {
        <!-- No celular os 8 estágios em chips ocupavam três linhas: vira uma lista de seleção. -->
        <mat-form-field class="estagio">
          <mat-label>Estágio</mat-label>
          <mat-select [value]="estagio() ?? 'TODOS'" (selectionChange)="filtrarEstagio($event.value)">
            <mat-option value="TODOS">Todos</mat-option>
            @for (e of estagios; track e[0]) { <mat-option [value]="e[0]">{{ e[1] }}</mat-option> }
          </mat-select>
        </mat-form-field>
      } @else {
        <mat-chip-listbox aria-label="Filtrar por estágio" [value]="estagio() ?? 'TODOS'" (change)="filtrarEstagio($event.value)">
          <mat-chip-option value="TODOS">Todos</mat-chip-option>
          @for (e of estagios; track e[0]) {
            <mat-chip-option [value]="e[0]">{{ e[1] }}</mat-chip-option>
          }
        </mat-chip-listbox>
      }
    </div>
    </div>

    @switch (estado()) {
      @case ('carregando') {
        <div class="esqueleto" aria-busy="true" aria-label="Carregando empresas"></div>
      }
      @case ('erro') {
        <p class="alerta" role="alert">Não foi possível carregar as empresas. Tente de novo em instantes.</p>
      }
      @default {
        @if (empresas().length === 0) {
          <div class="cartao vazio">
            @if (filtrando()) {
              <p>Nenhuma empresa com esse filtro.</p>
            } @else {
              <p>Nenhuma empresa ainda. Comece pelo CNPJ do primeiro cliente.</p>
              @if (sessao.pode('clientes:criar')) {
                <a mat-flat-button routerLink="/empresas/nova">Nova empresa</a>
              }
            }
          </div>
        } @else if (estreito()) {
          <!-- No celular, um cartão por empresa: nome, estágio e documento sempre visíveis, sem rolar para o lado. -->
          <ul class="cartoes" aria-label="Empresas cadastradas">
            @for (e of empresas(); track e.id) {
              <li>
                <a class="cartao cartao-empresa" [routerLink]="['/empresas', e.id]">
                  <span class="topo-cartao">
                    <span class="nome">{{ e.razaoSocial }}</span>
                    <span class="badge" [class.ok]="e.estagio === 'ATIVO'" [class.alerta-leve]="e.estagio === 'SUSPENSO'">{{ rotuloEstagio[e.estagio] }}</span>
                  </span>
                  @if (e.nomeFantasia) { <span class="fantasia">{{ e.nomeFantasia }}</span> }
                  <span class="detalhe"><span class="mono">{{ documento(e.documento) }}</span>@if (e.segmento) { · {{ segmentos[e.segmento] }} }</span>
                  <span class="detalhe">Atualizada em {{ e.atualizadoEm | date: 'dd/MM/yyyy' }}</span>
                </a>
              </li>
            }
          </ul>
        } @else {
          <div class="cartao tabela">
            <!-- Ordenação no navegador (a lista vem com até 200 empresas). "Atualizado" crescente mostra quem está parado há mais tempo. -->
            <table mat-table [dataSource]="ordenadas()" matSort (matSortChange)="ordem.set($event)">
              <caption class="sr">Empresas cadastradas</caption>
              <ng-container matColumnDef="razaoSocial">
                <th mat-header-cell *matHeaderCellDef scope="col" mat-sort-header sortActionDescription="Ordenar por nome">Empresa</th>
                <td mat-cell *matCellDef="let e">
                  <a class="nome" [routerLink]="['/empresas', e.id]">{{ e.razaoSocial }}</a>
                  @if (e.nomeFantasia) { <span class="fantasia">{{ e.nomeFantasia }}</span> }
                </td>
              </ng-container>
              <ng-container matColumnDef="documento">
                <th mat-header-cell *matHeaderCellDef scope="col">Documento</th>
                <td mat-cell *matCellDef="let e" class="mono">{{ documento(e.documento) }}</td>
              </ng-container>
              <ng-container matColumnDef="segmento">
                <th mat-header-cell *matHeaderCellDef scope="col">Segmento</th>
                <td mat-cell *matCellDef="let e">{{ e.segmento ? segmentos[e.segmento] : '—' }}</td>
              </ng-container>
              <ng-container matColumnDef="estagio">
                <th mat-header-cell *matHeaderCellDef scope="col" mat-sort-header sortActionDescription="Ordenar por estágio">Estágio</th>
                <td mat-cell *matCellDef="let e"><span class="badge" [class.ok]="e.estagio === 'ATIVO'" [class.alerta-leve]="e.estagio === 'SUSPENSO'">{{ rotuloEstagio[e.estagio] }}</span></td>
              </ng-container>
              <ng-container matColumnDef="atualizadoEm">
                <th mat-header-cell *matHeaderCellDef scope="col" mat-sort-header sortActionDescription="Ordenar pela última atualização">Atualizado</th>
                <td mat-cell *matCellDef="let e">{{ e.atualizadoEm | date: 'dd/MM/yyyy' }}</td>
              </ng-container>
              <tr mat-header-row *matHeaderRowDef="colunas"></tr>
              <tr mat-row *matRowDef="let e; columns: colunas" class="linha" (click)="abrir(e)"></tr>
            </table>
          </div>
        }
      }
    }
  `,
  styles: `
    .cabecalho { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; margin-bottom: 16px; }
    .cabecalho h1 { margin: 0; }
    .filtros { display: flex; flex-wrap: wrap; gap: 8px 24px; align-items: center; margin-bottom: 16px; }
    .busca { flex: 1 1 280px; max-width: 420px; }
    @media (max-width: 640px) { .busca { max-width: none; } .filtros { gap: 0 12px; } }
    .vazio { text-align: center; color: var(--ink-2); }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; }
    .linha { cursor: pointer; }
    .linha:hover { background: var(--bg-alt); }
    .nome { color: var(--ink); font-weight: 600; text-decoration: none; }
    .nome:hover { text-decoration: underline; }
    .fantasia { display: block; font-size: .875rem; color: var(--ink-2); }
    .mono { font-variant-numeric: tabular-nums; white-space: nowrap; }
    .estagio { flex: 1 1 160px; }
    .cartoes { list-style: none; margin: 0; padding: 0; display: grid; gap: 8px; }
    .cartao-empresa { display: block; padding: 12px 16px; color: var(--ink); text-decoration: none; }
    .cartao-empresa:hover { border-color: var(--ink-2); }
    .topo-cartao { display: flex; align-items: flex-start; justify-content: space-between; gap: 8px; }
    .detalhe { display: block; margin-top: 4px; font-size: .8125rem; color: var(--ink-2); }
  `,
})
export class ListaEmpresas {
  protected readonly sessao = inject(Sessao);
  private readonly router = inject(Router);
  protected readonly empresas = signal<Empresa[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  private readonly rota = inject(ActivatedRoute);
  /** Filtros vêm da URL (?estagio=...&q=...): ao abrir uma ficha e voltar, a lista continua filtrada. */
  protected readonly estagio = signal<Estagio | null>((this.rota.snapshot.queryParamMap.get('estagio') as Estagio | null) || null);
  protected readonly filtrando = signal(false);
  protected readonly busca = new FormControl(this.rota.snapshot.queryParamMap.get('q') ?? '', { nonNullable: true });
  protected readonly estreito = toSignal(
    inject(BreakpointObserver).observe('(max-width: 640px)').pipe(map((r) => r.matches)),
    { initialValue: false },
  );
  protected readonly colunas = ['razaoSocial', 'documento', 'segmento', 'estagio', 'atualizadoEm'];
  protected readonly segmentos: Record<string, string> = SEGMENTOS;
  protected readonly rotuloEstagio: Record<string, string> = ESTAGIOS;
  protected readonly estagios = opcoes(ESTAGIOS);
  protected readonly documento = formatarDocumento;
  private readonly estagioMudou = new Subject<void>();
  protected readonly ordem = signal<Sort>({ active: '', direction: '' });
  private readonly posicaoDoEstagio = Object.keys(ESTAGIOS);
  protected readonly ordenadas = computed(() => {
    const { active, direction } = this.ordem();
    const lista = this.empresas();
    if (!active || !direction) return lista;
    const chave = (e: Empresa): string | number =>
      active === 'estagio' ? this.posicaoDoEstagio.indexOf(e.estagio) : active === 'atualizadoEm' ? e.atualizadoEm : e.razaoSocial;
    const sinal = direction === 'asc' ? 1 : -1;
    return [...lista].sort((a, b) => {
      const x = chave(a), y = chave(b);
      return sinal * (typeof x === 'number' && typeof y === 'number' ? x - y : String(x).localeCompare(String(y), 'pt-BR'));
    });
  });

  constructor() {
    const api = inject(EmpresasApi);
    merge(this.busca.valueChanges.pipe(debounceTime(300), distinctUntilChanged()), this.estagioMudou)
      .pipe(
        startWith(null),
        tap((origem) => {
          this.filtrando.set(!!this.busca.value.trim() || !!this.estagio());
          // Na carga a URL já tem os filtros. Navegar aqui, no meio da navegação que abriu a tela,
          // deixava o menu lateral com o módulo anterior aceso.
          if (origem === null) return;
          this.router.navigate([], {
            queryParams: { estagio: this.estagio(), q: this.busca.value.trim() || null },
            replaceUrl: true,
          });
        }),
        switchMap(() =>
          api.listar({ estagio: this.estagio(), busca: this.busca.value }).pipe(
            catchError(() => {
              this.estado.set('erro');
              return EMPTY;
            }),
          ),
        ),
        takeUntilDestroyed(inject(DestroyRef)),
      )
      .subscribe((lista) => {
        this.empresas.set(lista);
        this.estado.set('ok');
      });
  }

  protected filtrarEstagio(e: Estagio | 'TODOS' | null | undefined): void {
    this.estagio.set(!e || e === 'TODOS' ? null : e);
    this.estagioMudou.next();
  }

  protected abrir(e: Empresa): void {
    this.router.navigate(['/empresas', e.id]);
  }
}
