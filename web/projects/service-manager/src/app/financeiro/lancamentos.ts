import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormArray, FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import {
  Conta,
  FinanceiroApi,
  Lado,
  Lancamento,
  ORIGENS_DO_LANCAMENTO,
  PedirMotivo,
  Sessao,
  baixarArquivo,
  contasLancaveis,
  csv,
  dataBr,
  dataIso,
  formatarMoeda,
  mensagemDeErro,
  mesDe,
  opcoes,
} from '@performa/shared';

/** Lançamento manual em partidas dobradas: um ou mais débitos e créditos com o mesmo total. */
@Component({
  selector: 'app-dialogo-lancamento',
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Novo lançamento</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        <p class="info">Ex.: integralização de capital (débito no banco, crédito no capital), empréstimo, compra de bem, transferência entre bancos.</p>
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
        <div class="linha">
          <mat-form-field class="curto">
            <mat-label>Data</mat-label>
            <input matInput type="date" formControlName="data" required />
          </mat-form-field>
          <mat-form-field>
            <mat-label>Histórico</mat-label>
            <input matInput formControlName="historico" maxlength="500" required cdkFocusInitial />
            <mat-error>Descreva o lançamento.</mat-error>
          </mat-form-field>
          <mat-form-field class="curto">
            <mat-label>Documento</mat-label>
            <input matInput formControlName="documento" maxlength="60" />
          </mat-form-field>
        </div>
        <div formArrayName="partidas">
          @for (p of partidas.controls; track $index; let i = $index) {
            <div class="partida" [formGroupName]="i">
              <mat-form-field class="lado">
                <mat-label>D/C</mat-label>
                <mat-select formControlName="lado">
                  <mat-option value="D">Débito</mat-option>
                  <mat-option value="C">Crédito</mat-option>
                </mat-select>
              </mat-form-field>
              <mat-form-field class="conta">
                <mat-label>Conta</mat-label>
                <mat-select formControlName="contaId" required>
                  @for (c of contas; track c.id) { <mat-option [value]="c.id">{{ c.codigo }} - {{ c.nome }}</mat-option> }
                </mat-select>
              </mat-form-field>
              <mat-form-field class="valor">
                <mat-label>Valor (R$)</mat-label>
                <input matInput type="number" min="0.01" step="0.01" formControlName="valor" required />
              </mat-form-field>
              <button mat-button type="button" (click)="remover(i)" [disabled]="partidas.length <= 2" [attr.aria-label]="'Remover partida ' + (i + 1)">Remover</button>
            </div>
          }
        </div>
        <div class="rodape">
          <button mat-stroked-button type="button" (click)="adicionar()">Adicionar partida</button>
          <span [class.ruim]="diferenca() !== 0">Débitos {{ moeda(totais().d) }} · Créditos {{ moeda(totais().c) }}
            @if (diferenca() !== 0) { · diferença {{ moeda(diferenca()) }} }</span>
        </div>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="enviando()">{{ enviando() ? 'Lançando…' : 'Lançar' }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .info { margin: 0 0 12px; color: var(--ink-2); }
    .linha, .partida { display: flex; gap: 16px 8px; flex-wrap: wrap; align-items: center; margin-top: 16px; }
    .linha mat-form-field { flex: 2 1 220px; }
    .linha .curto { flex: 1 1 130px; }
    .lado { flex: 0 0 120px; }
    .conta { flex: 3 1 260px; }
    .valor { flex: 1 1 120px; }
    .rodape { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 8px; margin-top: 8px; font-variant-numeric: tabular-nums; }
    .ruim { color: var(--perigo); }
  `,
})
export class DialogoLancamento {
  protected readonly contas = contasLancaveis(inject<Conta[]>(MAT_DIALOG_DATA));
  private readonly ref = inject<MatDialogRef<DialogoLancamento, Lancamento>>(MatDialogRef);
  private readonly api = inject(FinanceiroApi);
  private readonly fb = inject(FormBuilder).nonNullable;
  protected readonly moeda = formatarMoeda;
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly form = this.fb.group({
    data: [dataIso(), Validators.required],
    historico: ['', Validators.required],
    documento: [''],
    partidas: this.fb.array([this.partida('D'), this.partida('C')]),
  });
  private readonly valores = signal(this.form.getRawValue().partidas);
  protected readonly totais = computed(() => {
    const t = { d: 0, c: 0 };
    for (const p of this.valores()) t[p.lado === 'D' ? 'd' : 'c'] += Number(p.valor) || 0;
    return t;
  });
  protected readonly diferenca = computed(() => Math.round((this.totais().d - this.totais().c) * 100) / 100);

  constructor() {
    this.form.controls.partidas.valueChanges.subscribe(() => this.valores.set(this.form.getRawValue().partidas));
  }

  protected get partidas(): FormArray<FormGroup> {
    return this.form.controls.partidas as unknown as FormArray<FormGroup>;
  }

  private partida(lado: Lado) {
    return this.fb.group({ lado: [lado], contaId: ['', Validators.required], valor: [null as number | null, [Validators.required, Validators.min(0.01)]] });
  }

  protected adicionar(): void {
    this.form.controls.partidas.push(this.partida(this.diferenca() > 0 ? 'C' : 'D'));
  }

  protected remover(i: number): void {
    this.form.controls.partidas.removeAt(i);
  }

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    if (this.diferenca() !== 0) {
      this.erro.set('Os débitos precisam somar o mesmo que os créditos.');
      return;
    }
    const v = this.form.getRawValue();
    this.enviando.set(true);
    this.api
      .lancar({ data: v.data, historico: v.historico, documento: v.documento || null,
        partidas: v.partidas.map((p) => ({ contaId: p.contaId, lado: p.lado, valor: Number(p.valor) })) })
      .subscribe({
        next: (l) => this.ref.close(l),
        error: (e) => {
          this.enviando.set(false);
          this.erro.set(mensagemDeErro(e, 'Não foi possível lançar.'));
        },
      });
  }
}

/** Diário: todos os lançamentos do período, em ordem, com as partidas. */
@Component({
  selector: 'app-lancamentos',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form class="barra" [formGroup]="filtro" (ngSubmit)="carregar()">
      <mat-form-field><mat-label>De</mat-label><input matInput type="date" formControlName="de" /></mat-form-field>
      <mat-form-field><mat-label>Até</mat-label><input matInput type="date" formControlName="ate" /></mat-form-field>
      <mat-form-field>
        <mat-label>Origem</mat-label>
        <mat-select formControlName="origem">
          <mat-option value="">Todas</mat-option>
          @for (o of origens; track o[0]) { <mat-option [value]="o[0]">{{ o[1] }}</mat-option> }
        </mat-select>
      </mat-form-field>
      <mat-form-field class="busca"><mat-label>Buscar no histórico ou nº</mat-label><input matInput formControlName="busca" /></mat-form-field>
      <button mat-stroked-button type="submit">Filtrar</button>
      <span class="espaco"></span>
      <button mat-stroked-button type="button" (click)="exportar()" [disabled]="lista().length === 0">Baixar CSV</button>
      @if (sessao.pode('financeiro:editar')) { <button mat-flat-button type="button" (click)="novo()">Novo lançamento</button> }
    </form>
    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar os lançamentos.</p> }
      @default {
        @if (lista().length === 0) {
          <div class="cartao vazio"><p>Nenhum lançamento no período.</p></div>
        } @else {
          <div class="cartao tabela">
            <table>
              <caption class="sr">Lançamentos</caption>
              <thead><tr><th scope="col">Nº</th><th scope="col">Data</th><th scope="col">Histórico e partidas</th><th scope="col" class="valor">Débito</th><th scope="col" class="valor">Crédito</th><th scope="col"><span class="sr">Ações</span></th></tr></thead>
              @for (l of lista(); track l.id) {
                <tbody [class.estornado]="l.estornadoPor">
                  <tr class="cabeca">
                    <td>{{ l.numero }}</td>
                    <td>{{ data(l.data) }}</td>
                    <td><strong>{{ l.historico }}</strong>
                      <span class="badge">{{ origens2[l.origem] }}</span>
                      @if (l.estornadoPor) { <span class="badge">estornado</span> }
                      @if (l.documento) { <span class="sub"> · {{ l.documento }}</span> }
                    </td>
                    <td></td><td></td>
                    <td class="acoes">
                      @if (sessao.pode('financeiro:editar') && l.origem === 'MANUAL' && !l.estornadoPor) {
                        <button mat-button type="button" (click)="estornar(l)">Estornar</button>
                      }
                    </td>
                  </tr>
                  @for (p of l.partidas; track $index) {
                    <tr class="partida">
                      <td></td><td></td>
                      <td [class.credito]="p.lado === 'C'">{{ p.contaCodigo }} - {{ p.contaNome }}</td>
                      <td class="valor">{{ p.lado === 'D' ? moeda(p.valor) : '' }}</td>
                      <td class="valor">{{ p.lado === 'C' ? moeda(p.valor) : '' }}</td>
                      <td></td>
                    </tr>
                  }
                </tbody>
              }
            </table>
          </div>
        }
      }
    }
  `,
  styles: `
    .barra { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; margin-bottom: 12px; }
    .barra mat-form-field { width: 160px; }
    .barra .busca { width: 220px; }
    .espaco { flex: 1; }
    .vazio { text-align: center; color: var(--ink-2); }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; }
    th, td { padding: 6px 8px; text-align: left; }
    thead th { border-bottom: 1px solid var(--line); }
    tbody { border-bottom: 1px solid var(--line); }
    .cabeca td { padding-top: 10px; }
    .partida td { color: var(--ink-2); padding-top: 2px; padding-bottom: 2px; }
    .credito { padding-left: 32px !important; }
    .estornado { opacity: .65; }
    .badge { margin-left: 8px; font-weight: 400; }
    .sub { color: var(--ink-2); }
    .valor { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
    .acoes { text-align: right; }
  `,
})
export class Lancamentos {
  private readonly api = inject(FinanceiroApi);
  private readonly dialogo = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly motivo = inject(PedirMotivo);
  protected readonly sessao = inject(Sessao);
  protected readonly lista = signal<Lancamento[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly origens = opcoes(ORIGENS_DO_LANCAMENTO);
  protected readonly origens2: Record<string, string> = ORIGENS_DO_LANCAMENTO;
  protected readonly moeda = formatarMoeda;
  protected readonly data = dataBr;
  private contas: Conta[] = [];
  protected readonly filtro = inject(FormBuilder).nonNullable.group({ ...mesDe(), origem: '', busca: '' });

  constructor() {
    this.api.contas().subscribe((c) => (this.contas = c));
    this.carregar();
  }

  protected carregar(): void {
    this.estado.set('carregando');
    this.api.lancamentos(this.filtro.getRawValue()).subscribe({
      next: (l) => {
        this.lista.set(l);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }

  protected novo(): void {
    this.dialogo.open(DialogoLancamento, { data: this.contas, width: '820px', maxWidth: '96vw' }).afterClosed()
      .subscribe((l) => l && this.carregar());
  }

  protected estornar(l: Lancamento): void {
    this.motivo
      .abrir({ titulo: `Estornar lançamento nº ${l.numero}`, texto: 'O lançamento fica no livro e ganha um lançamento inverso, como manda a escrituração.', rotulo: 'Motivo', confirmar: 'Estornar' })
      .subscribe((m) => this.api.estornar(l.id, m).subscribe({
        next: () => this.carregar(),
        error: (e) => this.snack.open(mensagemDeErro(e, 'Não foi possível estornar.'), 'OK'),
      }));
  }

  protected exportar(): void {
    const linhas: (string | number | null)[][] = [];
    for (const l of this.lista()) {
      for (const p of l.partidas) {
        linhas.push([l.numero, dataBr(l.data), l.historico, l.documento, ORIGENS_DO_LANCAMENTO[l.origem], p.contaCodigo, p.contaNome,
          p.lado === 'D' ? p.valor : null, p.lado === 'C' ? p.valor : null]);
      }
    }
    baixarArquivo('diario.csv', csv(['Nº', 'Data', 'Histórico', 'Documento', 'Origem', 'Conta', 'Nome da conta', 'Débito', 'Crédito'], linhas));
  }
}
