import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatChipsModule } from '@angular/material/chips';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import {
  Conta,
  Despesa,
  FinanceiroApi,
  STATUS_DESPESA,
  Sessao,
  StatusDaDespesa,
  baixarArquivo,
  contasLancaveis,
  csv,
  dataBr,
  dataIso,
  formatarMoeda,
  mensagemDeErro,
  opcoes,
  PedirMotivo,
} from '@performa/shared';

/** Nova despesa (conta a pagar). A conta pode ser de custo/despesa ou do Ativo (compra de um bem). */
@Component({
  selector: 'app-dialogo-despesa',
  imports: [ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Nova despesa</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
        <mat-form-field class="campo">
          <mat-label>Descrição</mat-label>
          <input matInput formControlName="descricao" maxlength="300" required cdkFocusInitial />
          <mat-error>Descreva a despesa.</mat-error>
        </mat-form-field>
        <div class="linha">
          <mat-form-field>
            <mat-label>Fornecedor</mat-label>
            <input matInput formControlName="fornecedor" maxlength="200" />
          </mat-form-field>
          <mat-form-field>
            <mat-label>Documento (NF, boleto)</mat-label>
            <input matInput formControlName="documento" maxlength="60" />
          </mat-form-field>
        </div>
        <mat-form-field class="campo">
          <mat-label>Conta</mat-label>
          <mat-select formControlName="contaId" required>
            <mat-optgroup label="Custos e despesas">
              @for (c of despesas; track c.id) { <mat-option [value]="c.id">{{ c.codigo }} - {{ c.nome }}</mat-option> }
            </mat-optgroup>
            <mat-optgroup label="Ativo (compra de bem ou adiantamento)">
              @for (c of ativos; track c.id) { <mat-option [value]="c.id">{{ c.codigo }} - {{ c.nome }}</mat-option> }
            </mat-optgroup>
          </mat-select>
          <mat-error>Escolha a conta.</mat-error>
        </mat-form-field>
        <div class="linha">
          <mat-form-field>
            <mat-label>Valor (R$)</mat-label>
            <input matInput type="number" min="0.01" step="0.01" formControlName="valor" required />
          </mat-form-field>
          <mat-form-field>
            <mat-label>Vencimento</mat-label>
            <input matInput type="date" formControlName="vencimento" required />
          </mat-form-field>
          <mat-form-field>
            <mat-label>Competência</mat-label>
            <input matInput type="date" formControlName="competencia" />
            <mat-hint>Quando a despesa aconteceu (padrão: vencimento)</mat-hint>
          </mat-form-field>
        </div>
        <mat-checkbox formControlName="jaPaga">Já está paga</mat-checkbox>
        @if (form.controls.jaPaga.value) {
          <div class="linha">
            <mat-form-field>
              <mat-label>Paga em</mat-label>
              <input matInput type="date" formControlName="pagaEm" />
            </mat-form-field>
            <mat-form-field>
              <mat-label>Saiu de</mat-label>
              <mat-select formControlName="contaPagamentoId">
                <mat-option [value]="null">Banco padrão</mat-option>
                @for (c of bancos; track c.id) { <mat-option [value]="c.id">{{ c.codigo }} - {{ c.nome }}</mat-option> }
              </mat-select>
            </mat-form-field>
          </div>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="enviando()">{{ enviando() ? 'Salvando…' : 'Registrar despesa' }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .campo { width: 100%; margin-top: 16px; }
    .linha { display: flex; gap: 16px 12px; flex-wrap: wrap; margin-top: 16px; }
    .linha mat-form-field { flex: 1 1 150px; }
  `,
})
export class DialogoDespesa {
  private readonly contas = inject<Conta[]>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoDespesa, Despesa>>(MatDialogRef);
  private readonly api = inject(FinanceiroApi);
  protected readonly despesas = contasLancaveis(this.contas, ['DESPESA']);
  protected readonly ativos = contasLancaveis(this.contas, ['ATIVO']).filter((c) => !c.disponibilidade);
  protected readonly bancos = contasLancaveis(this.contas).filter((c) => c.disponibilidade);
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    descricao: ['', Validators.required],
    fornecedor: [''],
    documento: [''],
    contaId: ['', Validators.required],
    valor: [null as number | null, [Validators.required, Validators.min(0.01)]],
    vencimento: [dataIso(), Validators.required],
    competencia: [''],
    jaPaga: [false],
    pagaEm: [dataIso()],
    contaPagamentoId: [null as string | null],
  });

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.enviando.set(true);
    this.api
      .registrarDespesa({
        descricao: v.descricao, fornecedor: v.fornecedor || null, documento: v.documento || null, contaId: v.contaId,
        competencia: v.competencia || null, vencimento: v.vencimento, valor: Number(v.valor), observacoes: null,
        pagaEm: v.jaPaga ? v.pagaEm : null, contaPagamentoId: v.jaPaga ? v.contaPagamentoId : null,
      })
      .subscribe({
        next: (d) => this.ref.close(d),
        error: (e) => {
          this.enviando.set(false);
          this.erro.set(mensagemDeErro(e, 'Não foi possível registrar a despesa.'));
        },
      });
  }
}

/** Pagamento de uma despesa pendente. */
@Component({
  selector: 'app-dialogo-pagar',
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Pagar despesa</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        <p>{{ d.despesa.descricao }} · {{ moeda(d.despesa.valor) }}</p>
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
        <div class="linha">
          <mat-form-field>
            <mat-label>Data do pagamento</mat-label>
            <input matInput type="date" formControlName="data" required />
          </mat-form-field>
          <mat-form-field>
            <mat-label>Saiu de</mat-label>
            <mat-select formControlName="contaId">
              <mat-option [value]="null">Banco padrão</mat-option>
              @for (c of bancos; track c.id) { <mat-option [value]="c.id">{{ c.codigo }} - {{ c.nome }}</mat-option> }
            </mat-select>
          </mat-form-field>
        </div>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="enviando()">Pagar</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `.linha { display: flex; gap: 16px 12px; flex-wrap: wrap; margin-top: 8px; } .linha mat-form-field { flex: 1 1 160px; }`,
})
export class DialogoPagar {
  protected readonly d = inject<{ despesa: Despesa; contas: Conta[] }>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoPagar, Despesa>>(MatDialogRef);
  private readonly api = inject(FinanceiroApi);
  protected readonly bancos = contasLancaveis(this.d.contas).filter((c) => c.disponibilidade);
  protected readonly moeda = formatarMoeda;
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    data: [dataIso(), Validators.required],
    contaId: [null as string | null],
  });

  protected salvar(): void {
    const v = this.form.getRawValue();
    this.enviando.set(true);
    this.api.pagar(this.d.despesa.id, v.data, v.contaId).subscribe({
      next: (d) => this.ref.close(d),
      error: (e) => {
        this.enviando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível registrar o pagamento.'));
      },
    });
  }
}

/** Despesas: contas a pagar, do registro ao pagamento. */
@Component({
  selector: 'app-despesas',
  imports: [MatButtonModule, MatChipsModule, MatMenuModule, MatTableModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="barra">
      <mat-chip-listbox aria-label="Filtrar por situação" [value]="status() ?? 'TODAS'" (change)="filtrar($event.value)">
        @for (s of todos; track s[0]) { <mat-chip-option [value]="s[0]">{{ s[1] }}</mat-chip-option> }
        <mat-chip-option value="TODAS">Todas</mat-chip-option>
      </mat-chip-listbox>
      <div class="acoes">
        <button mat-stroked-button type="button" (click)="exportar()" [disabled]="lista().length === 0">Baixar CSV</button>
        @if (sessao.pode('financeiro:editar')) { <button mat-flat-button type="button" (click)="nova()">Nova despesa</button> }
      </div>
    </div>
    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando despesas"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar as despesas.</p> }
      @default {
        @if (lista().length === 0) {
          <div class="cartao vazio"><p>Nenhuma despesa aqui.</p></div>
        } @else {
          <p class="total">{{ lista().length }} despesa(s) · {{ moeda(total()) }}</p>
          <div class="cartao tabela">
            <table mat-table [dataSource]="lista()">
              <caption class="sr">Despesas</caption>
              <ng-container matColumnDef="vencimento">
                <th mat-header-cell *matHeaderCellDef scope="col">Vencimento</th>
                <td mat-cell *matCellDef="let d">{{ data(d.vencimento) }}</td>
              </ng-container>
              <ng-container matColumnDef="descricao">
                <th mat-header-cell *matHeaderCellDef scope="col">Descrição</th>
                <td mat-cell *matCellDef="let d">{{ d.descricao }}<div class="sub">{{ d.fornecedor ?? 'Sem fornecedor' }}{{ d.documento ? ' · ' + d.documento : '' }}</div></td>
              </ng-container>
              <ng-container matColumnDef="conta">
                <th mat-header-cell *matHeaderCellDef scope="col">Conta</th>
                <td mat-cell *matCellDef="let d">{{ d.contaCodigo }} - {{ d.contaNome }}</td>
              </ng-container>
              <ng-container matColumnDef="valor">
                <th mat-header-cell *matHeaderCellDef scope="col" class="valor">Valor</th>
                <td mat-cell *matCellDef="let d" class="valor">{{ moeda(d.valor) }}</td>
              </ng-container>
              <ng-container matColumnDef="status">
                <th mat-header-cell *matHeaderCellDef scope="col">Situação</th>
                <td mat-cell *matCellDef="let d">
                  <span [class]="'badge ' + (d.atrasada ? 'ruim' : d.status === 'PAGA' ? 'ok' : '')">{{ d.atrasada ? 'Atrasada' : rotulo[d.status] }}</span>
                  @if (d.pagaEm) { <div class="sub">{{ data(d.pagaEm) }}</div> }
                </td>
              </ng-container>
              <ng-container matColumnDef="acoes">
                <th mat-header-cell *matHeaderCellDef scope="col"><span class="sr">Ações</span></th>
                <td mat-cell *matCellDef="let d" class="acoes-linha">
                  @if (sessao.pode('financeiro:editar') && d.status !== 'CANCELADA') {
                    <button mat-button type="button" [matMenuTriggerFor]="menu" [attr.aria-label]="'Ações da despesa ' + d.descricao">Ações</button>
                    <mat-menu #menu="matMenu">
                      @if (d.status === 'PENDENTE') {
                        <button mat-menu-item type="button" (click)="pagar(d)">Pagar</button>
                        <button mat-menu-item type="button" (click)="cancelar(d)">Cancelar despesa</button>
                      } @else {
                        <button mat-menu-item type="button" (click)="desfazer(d)">Desfazer pagamento</button>
                      }
                    </mat-menu>
                  }
                </td>
              </ng-container>
              <tr mat-header-row *matHeaderRowDef="colunas"></tr>
              <tr mat-row *matRowDef="let d; columns: colunas"></tr>
            </table>
          </div>
        }
      }
    }
  `,
  styles: `
    .barra { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; margin-bottom: 12px; }
    .acoes { display: flex; gap: 8px; }
    .total { color: var(--ink-2); margin: 0 0 12px; }
    .vazio { text-align: center; color: var(--ink-2); }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; }
    .sub { color: var(--ink-2); font-size: .8125rem; }
    .badge.ruim { background: var(--perigo-bg); color: var(--perigo); border-color: transparent; }
    .valor { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
    .acoes-linha { text-align: right; }
  `,
})
export class Despesas {
  private readonly api = inject(FinanceiroApi);
  private readonly dialogo = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly motivo = inject(PedirMotivo);
  protected readonly sessao = inject(Sessao);
  protected readonly lista = signal<Despesa[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly status = signal<StatusDaDespesa | null>('PENDENTE');
  private contas: Conta[] = [];
  protected readonly todos = opcoes(STATUS_DESPESA);
  protected readonly rotulo: Record<string, string> = STATUS_DESPESA;
  protected readonly moeda = formatarMoeda;
  protected readonly data = dataBr;
  protected readonly colunas = ['vencimento', 'descricao', 'conta', 'valor', 'status', 'acoes'];
  protected readonly total = computed(() => this.lista().reduce((s, d) => s + d.valor, 0));

  constructor() {
    this.api.contas().subscribe((c) => (this.contas = c));
    this.carregar();
  }

  protected filtrar(v: string | null | undefined): void {
    this.status.set(!v || v === 'TODAS' ? null : (v as StatusDaDespesa));
    this.carregar();
  }

  protected nova(): void {
    this.dialogo.open(DialogoDespesa, { data: this.contas, width: '600px', maxWidth: '96vw' }).afterClosed()
      .subscribe((d) => d && this.carregar());
  }

  protected pagar(d: Despesa): void {
    this.dialogo.open(DialogoPagar, { data: { despesa: d, contas: this.contas }, width: '480px', maxWidth: '96vw' })
      .afterClosed().subscribe((p) => p && this.carregar());
  }

  protected desfazer(d: Despesa): void {
    this.motivo
      .abrir({
        titulo: 'Desfazer pagamento',
        texto: `${d.descricao} (${formatarMoeda(d.valor)}): o lançamento do pagamento é estornado e a despesa volta a ficar a pagar.`,
        rotulo: 'Motivo',
        confirmar: 'Desfazer',
      })
      .subscribe((m) =>
        this.api.desfazerPagamento(d.id, m).subscribe({
          next: () => this.carregar(),
          error: (e) => this.snack.open(mensagemDeErro(e, 'Não foi possível desfazer.'), 'OK'),
        }),
      );
  }

  protected cancelar(d: Despesa): void {
    this.api.cancelarDespesa(d.id).subscribe({
      next: () => {
        this.snack.open('Despesa cancelada e estornada no livro.', 'OK');
        this.carregar();
      },
      error: (e) => this.snack.open(mensagemDeErro(e, 'Não foi possível cancelar.'), 'OK'),
    });
  }

  protected exportar(): void {
    baixarArquivo('despesas.csv', csv(
      ['Vencimento', 'Descrição', 'Fornecedor', 'Documento', 'Conta', 'Valor', 'Situação', 'Paga em'],
      this.lista().map((d) => [dataBr(d.vencimento), d.descricao, d.fornecedor, d.documento,
        `${d.contaCodigo} - ${d.contaNome}`, d.valor, STATUS_DESPESA[d.status], d.pagaEm ? dataBr(d.pagaEm) : null]),
    ));
  }

  private carregar(): void {
    this.estado.set('carregando');
    this.api.despesas({ status: this.status() }).subscribe({
      next: (l) => {
        this.lista.set(this.status() === 'PENDENTE' ? [...l].reverse() : l);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
