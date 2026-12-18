import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatDialog } from '@angular/material/dialog';
import { MatMenuModule } from '@angular/material/menu';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import {
  Cobranca,
  ConfiguracaoFinanceira,
  Conta,
  FinanceiroApi,
  PedirMotivo,
  STATUS_COBRANCA,
  Sessao,
  StatusDaCobranca,
  TIPOS_DE_COBRANCA,
  baixarArquivo,
  competencia,
  csv,
  dataBr,
  formatarMoeda,
  mensagemDeErro,
  opcoes,
} from '@performa/shared';

import { DialogoCobranca, DialogoReceber, DialogoRegras } from './dialogos-receitas';

/** Receitas: as cobranças (contas a receber), com baixa, cancelamento e envio ao banco. */
@Component({
  selector: 'app-receitas',
  imports: [MatButtonModule, MatChipsModule, MatMenuModule, MatTableModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="barra">
      <mat-chip-listbox aria-label="Filtrar por situação" [value]="status() ?? 'ABERTAS'" (change)="filtrar($event.value)">
        <mat-chip-option value="ABERTAS">Em aberto</mat-chip-option>
        @for (s of todos; track s[0]) { <mat-chip-option [value]="s[0]">{{ s[1] }}</mat-chip-option> }
        <mat-chip-option value="TODAS">Todas</mat-chip-option>
      </mat-chip-listbox>
      <div class="acoes">
        <button mat-stroked-button type="button" (click)="exportar()" [disabled]="lista().length === 0">Baixar CSV</button>
        @if (config(); as c) {
          <button mat-stroked-button type="button" (click)="regras(c)">Regras do faturamento</button>
        }
        @if (sessao.pode('financeiro:editar')) {
          <button mat-flat-button type="button" (click)="nova()">Nova cobrança</button>
        }
      </div>
    </div>

    @if (config(); as c) {
      <p class="dica">
        Mensalidades vencem todo dia {{ c.diaVencimento }} e nascem {{ c.antecedenciaDias }} dias antes.
        {{ c.bancoConfigurado ? 'Vão para o Asaas, que avisa o cliente.' : 'Asaas desligado: a baixa é à mão.' }}
      </p>
    }

    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando cobranças"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar as cobranças.</p> }
      @default {
        @if (lista().length === 0) {
          <div class="cartao vazio"><p>Nenhuma cobrança aqui.</p></div>
        } @else {
          <p class="total">{{ lista().length }} cobrança(s) · {{ moeda(total()) }}</p>
          <div class="cartao tabela">
            <table mat-table [dataSource]="lista()">
              <caption class="sr">Cobranças</caption>
              <ng-container matColumnDef="vencimento">
                <th mat-header-cell *matHeaderCellDef scope="col">Vencimento</th>
                <td mat-cell *matCellDef="let c">{{ data(c.vencimento) }}</td>
              </ng-container>
              <ng-container matColumnDef="cliente">
                <th mat-header-cell *matHeaderCellDef scope="col">Cliente</th>
                <td mat-cell *matCellDef="let c"><a class="nome" [routerLink]="['/empresas', c.empresaId]">{{ c.empresaNome ?? '—' }}</a></td>
              </ng-container>
              <ng-container matColumnDef="descricao">
                <th mat-header-cell *matHeaderCellDef scope="col">Descrição</th>
                <td mat-cell *matCellDef="let c">
                  {{ c.descricao }}
                  <div class="sub">{{ tipos[c.tipo] }} · competência {{ comp(c.competencia) }}@if (c.gateway === 'ASAAS') { · Asaas }</div>
                  @if (c.erroEnvio) { <div class="sub ruim">Não foi ao banco: {{ c.erroEnvio }}</div> }
                </td>
              </ng-container>
              <ng-container matColumnDef="valor">
                <th mat-header-cell *matHeaderCellDef scope="col" class="valor">Valor</th>
                <td mat-cell *matCellDef="let c" class="valor">{{ moeda(c.valor) }}</td>
              </ng-container>
              <ng-container matColumnDef="status">
                <th mat-header-cell *matHeaderCellDef scope="col">Situação</th>
                <td mat-cell *matCellDef="let c">
                  <span [class]="'badge ' + classe(c)">{{ rotulo[c.status] }}{{ c.diasDeAtraso > 0 && c.status !== 'RECEBIDA' && c.status !== 'CANCELADA' ? ' · ' + c.diasDeAtraso + ' dia(s)' : '' }}</span>
                  @if (c.status === 'RECEBIDA') { <div class="sub">{{ data(c.recebidaEm) }} · {{ moeda(c.valorRecebido) }}</div> }
                </td>
              </ng-container>
              <ng-container matColumnDef="acoes">
                <th mat-header-cell *matHeaderCellDef scope="col"><span class="sr">Ações</span></th>
                <td mat-cell *matCellDef="let c" class="acoes-linha">
                  @if (c.linkPagamento) { <a mat-button [href]="c.linkPagamento" target="_blank" rel="noopener">Fatura</a> }
                  @if (sessao.pode('financeiro:editar') && (c.status === 'PENDENTE' || c.status === 'VENCIDA')) {
                    <button mat-button type="button" [matMenuTriggerFor]="menu" [attr.aria-label]="'Ações da cobrança ' + c.descricao">Ações</button>
                    <mat-menu #menu="matMenu">
                      <button mat-menu-item type="button" (click)="receber(c)">Registrar recebimento</button>
                      @if (!c.idExterno && config()?.bancoConfigurado) {
                        <button mat-menu-item type="button" (click)="enviar(c)">{{ c.erroEnvio ? 'Tentar enviar de novo' : 'Enviar ao Asaas' }}</button>
                      }
                      <button mat-menu-item type="button" (click)="cancelar(c)">Cancelar cobrança</button>
                    </mat-menu>
                  }
                </td>
              </ng-container>
              <tr mat-header-row *matHeaderRowDef="colunas"></tr>
              <tr mat-row *matRowDef="let c; columns: colunas"></tr>
            </table>
          </div>
        }
      }
    }
  `,
  styles: `
    .barra { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; margin-bottom: 12px; }
    .acoes { display: flex; gap: 8px; flex-wrap: wrap; }
    .dica, .total { color: var(--ink-2); margin: 0 0 12px; }
    .vazio { text-align: center; color: var(--ink-2); }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; }
    .nome { color: var(--ink); font-weight: 600; text-decoration: none; }
    .sub { color: var(--ink-2); font-size: .8125rem; }
    .ruim { color: var(--perigo); }
    .badge.ruim { background: var(--perigo-bg); color: var(--perigo); border-color: transparent; }
    .valor { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
    .acoes-linha { text-align: right; white-space: nowrap; }
  `,
})
export class Receitas {
  private readonly api = inject(FinanceiroApi);
  private readonly dialogo = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly motivo = inject(PedirMotivo);
  protected readonly sessao = inject(Sessao);
  protected readonly lista = signal<Cobranca[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  /** null = em aberto (pendentes e vencidas); 'TODAS' = sem filtro. */
  protected readonly status = signal<StatusDaCobranca | 'TODAS' | null>(null);
  protected readonly config = signal<ConfiguracaoFinanceira | null>(null);
  private contas: Conta[] = [];
  protected readonly todos = opcoes(STATUS_COBRANCA);
  protected readonly rotulo: Record<string, string> = STATUS_COBRANCA;
  protected readonly tipos = TIPOS_DE_COBRANCA;
  protected readonly moeda = formatarMoeda;
  protected readonly data = dataBr;
  protected readonly comp = competencia;
  protected readonly colunas = ['vencimento', 'cliente', 'descricao', 'valor', 'status', 'acoes'];
  protected readonly total = computed(() => this.lista().reduce((s, c) => s + c.valor, 0));

  constructor() {
    this.api.configuracao().subscribe((c) => this.config.set(c));
    this.api.contas().subscribe((c) => (this.contas = c));
    this.carregar();
  }

  protected classe(c: Cobranca): string {
    return { PENDENTE: '', VENCIDA: 'ruim', RECEBIDA: 'ok', CANCELADA: '' }[c.status];
  }

  protected filtrar(v: string | null | undefined): void {
    this.status.set(!v || v === 'ABERTAS' ? null : (v as StatusDaCobranca | 'TODAS'));
    this.carregar();
  }

  protected nova(): void {
    this.dialogo
      .open(DialogoCobranca, { data: { contas: this.contas, bancoConfigurado: !!this.config()?.bancoConfigurado }, width: '560px', maxWidth: '96vw' })
      .afterClosed()
      .subscribe((c) => c && this.carregar());
  }

  protected regras(c: ConfiguracaoFinanceira): void {
    if (!this.sessao.pode('financeiro:configurar')) {
      this.snack.open('Só quem configura o financeiro muda as regras.', 'OK');
      return;
    }
    this.dialogo
      .open(DialogoRegras, { data: c, width: '560px', maxWidth: '96vw' })
      .afterClosed()
      .subscribe((nova) => nova && this.config.set(nova));
  }

  protected receber(c: Cobranca): void {
    this.dialogo
      .open(DialogoReceber, { data: { cobranca: c, contas: this.contas }, width: '520px', maxWidth: '96vw' })
      .afterClosed()
      .subscribe((r) => r && this.carregar());
  }

  protected enviar(c: Cobranca): void {
    this.api.enviarAoBanco(c.id).subscribe({
      next: () => {
        this.snack.open('Cobrança enviada ao Asaas.', 'OK');
        this.carregar();
      },
      error: (e) => this.snack.open(mensagemDeErro(e, 'O banco não aceitou a cobrança.'), 'OK'),
    });
  }

  protected cancelar(c: Cobranca): void {
    this.motivo
      .abrir({
        titulo: 'Cancelar cobrança',
        texto: `${c.descricao} (${formatarMoeda(c.valor)}). A receita é estornada no livro${c.idExterno ? ' e a cobrança some do Asaas' : ''}.`,
        rotulo: 'Motivo',
        confirmar: 'Cancelar cobrança',
      })
      .subscribe((m) =>
        this.api.cancelarCobranca(c.id, m).subscribe({
          next: () => this.carregar(),
          error: (e) => this.snack.open(mensagemDeErro(e, 'Não foi possível cancelar.'), 'OK'),
        }),
      );
  }

  protected exportar(): void {
    baixarArquivo(
      'cobrancas.csv',
      csv(
        ['Vencimento', 'Cliente', 'Contrato', 'Tipo', 'Competência', 'Descrição', 'Valor', 'Situação', 'Recebida em', 'Valor recebido'],
        this.lista().map((c) => [
          dataBr(c.vencimento), c.empresaNome, c.contratoNumero, TIPOS_DE_COBRANCA[c.tipo], competencia(c.competencia),
          c.descricao, c.valor, STATUS_COBRANCA[c.status], c.recebidaEm ? dataBr(c.recebidaEm) : null, c.valorRecebido,
        ]),
      ),
    );
  }

  private carregar(): void {
    this.estado.set('carregando');
    const s = this.status();
    this.api.cobrancas({ status: s === 'TODAS' ? null : s }).subscribe({
      next: (l) => {
        this.lista.set(s === null ? l.filter((c) => c.status === 'PENDENTE' || c.status === 'VENCIDA').reverse() : l);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
