import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import {
  COBRANCA_SERVICO,
  CatalogoApi,
  CobrancaServico,
  DadosServico,
  ServicoDoCatalogo,
  formatarMoeda,
  mensagemDeErro,
  opcoes,
} from '@performa/shared';
import { Observable, firstValueFrom } from 'rxjs';

interface DadosDialogo {
  servico: ServicoDoCatalogo | null;
  gravar: (d: DadosServico) => Observable<ServicoDoCatalogo>;
}

/** Novo serviço ou edição. */
@Component({
  selector: 'app-dialogo-servico',
  imports: [ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>{{ dados.servico ? 'Editar serviço' : 'Novo serviço' }}</h2>
    <form [formGroup]="form" (ngSubmit)="enviar()" novalidate>
      <mat-dialog-content>
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
        <div class="grade">
          <mat-form-field class="largo">
            <mat-label>Nome</mat-label>
            <input matInput formControlName="nome" required cdkFocusInitial (blur)="sugerirCodigo()" />
            <mat-hint>Como aparece no contrato.</mat-hint>
            <mat-error>Informe o nome.</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Código</mat-label>
            <input matInput formControlName="codigo" required />
            <mat-hint>Identificador fixo, ex.: whatsapp_oficial</mat-hint>
            <mat-error>Letras minúsculas, números e _ (começando por letra).</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Cobrança</mat-label>
            <mat-select formControlName="cobranca">
              @for (c of cobrancas; track c[0]) { <mat-option [value]="c[0]">{{ c[1] }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>{{ form.controls.cobranca.value === 'POR_USUARIO' ? 'Valor por usuário (R$/mês)' : 'Valor mensal (R$)' }}</mat-label>
            <input matInput formControlName="valorMensal" type="number" min="0" step="0.01" inputmode="decimal" required />
            <mat-error>Informe um valor de 0 para cima.</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Implantação (R$, uma vez)</mat-label>
            <input matInput formControlName="valorImplantacao" type="number" min="0" step="0.01" inputmode="decimal" />
            <mat-error>Valor de 0 para cima.</mat-error>
          </mat-form-field>
          <mat-form-field class="largo">
            <mat-label>Descrição</mat-label>
            <textarea matInput formControlName="descricao" rows="2"></textarea>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Ordem na lista</mat-label>
            <input matInput formControlName="ordem" type="number" min="0" step="1" />
          </mat-form-field>
          <mat-checkbox formControlName="ativo">Disponível para novos contratos</mat-checkbox>
        </div>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="salvando()">Salvar</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .grade { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px 16px; align-items: start; }
    .largo { grid-column: 1 / -1; }
    @media (max-width: 600px) { .grade { grid-template-columns: 1fr; } }
    mat-checkbox { align-self: center; }
  `,
})
export class DialogoServico {
  protected readonly dados = inject<DadosDialogo>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<DialogoServico>);
  protected readonly erro = signal<string | null>(null);
  protected readonly salvando = signal(false);
  protected readonly cobrancas = opcoes(COBRANCA_SERVICO);
  private readonly s = this.dados.servico;

  protected readonly form = inject(FormBuilder).nonNullable.group({
    nome: [this.s?.nome ?? '', [Validators.required, Validators.maxLength(150)]],
    codigo: [this.s?.codigo ?? '', [Validators.required, Validators.pattern(/^[a-z][a-z0-9_]{1,59}$/)]],
    cobranca: [(this.s?.cobranca ?? 'MENSAL') as CobrancaServico],
    valorMensal: [this.s?.valorMensal ?? (null as unknown as number), [Validators.required, Validators.min(0)]],
    valorImplantacao: [this.s?.valorImplantacao ?? 0, Validators.min(0)],
    descricao: [this.s?.descricao ?? '', Validators.maxLength(500)],
    ordem: [this.s?.ordem ?? 0],
    ativo: [this.s?.ativo ?? true],
  });

  /** Sugere o código a partir do nome, enquanto ele estiver vazio. */
  protected sugerirCodigo(): void {
    const c = this.form.controls.codigo;
    if (c.value) return;
    const sugestao = this.form.controls.nome.value
      .normalize('NFD')
      .replace(/[̀-ͯ]/g, '')
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '_')
      .replace(/^_+|_+$/g, '')
      .replace(/^(\d)/, 's_$1')
      .slice(0, 60);
    if (sugestao.length > 1) c.setValue(sugestao);
  }

  protected enviar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.salvando.set(true);
    this.erro.set(null);
    this.dados
      .gravar({ ...v, descricao: v.descricao.trim() || null, valorImplantacao: v.valorImplantacao ?? 0, ordem: v.ordem ?? 0 })
      .subscribe({
        next: (r) => this.ref.close(r),
        error: (e) => {
          this.salvando.set(false);
          this.erro.set(mensagemDeErro(e, 'Não foi possível salvar o serviço.'));
        },
      });
  }
}

/** Configurações > Serviços e preços: o catálogo de onde saem os itens dos contratos. */
@Component({
  selector: 'app-servicos',
  imports: [MatButtonModule, MatTableModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="topo">
      <p class="mudo">Serviços que a Performa oferece. No contrato, “Adicionar do catálogo” preenche o item com estes valores,
        que ainda podem ser ajustados por contrato. Mudar um preço aqui não altera contratos já feitos.</p>
      <button mat-flat-button type="button" (click)="novo()">Novo serviço</button>
    </div>
    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando serviços"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar o catálogo.</p> }
      @default {
        @if (servicos().length === 0) {
          <div class="cartao vazio"><p>Nenhum serviço cadastrado ainda. Comece pelo que mais vende, por exemplo a stack n8n com IA.</p></div>
        } @else {
          <div class="cartao tabela">
            <table mat-table [dataSource]="servicos()">
              <caption class="sr">Serviços do catálogo</caption>
              <ng-container matColumnDef="nome">
                <th mat-header-cell *matHeaderCellDef scope="col">Serviço</th>
                <td mat-cell *matCellDef="let s">
                  <button type="button" class="nome" (click)="editar(s)">{{ s.nome }}</button>
                  <span class="codigo">{{ s.codigo }}</span>
                </td>
              </ng-container>
              <ng-container matColumnDef="cobranca">
                <th mat-header-cell *matHeaderCellDef scope="col">Cobrança</th>
                <td mat-cell *matCellDef="let s">{{ cobranca[s.cobranca] }}</td>
              </ng-container>
              <ng-container matColumnDef="mensal">
                <th mat-header-cell *matHeaderCellDef scope="col" class="numero">Mensal</th>
                <td mat-cell *matCellDef="let s" class="numero">{{ moeda(s.valorMensal) }}</td>
              </ng-container>
              <ng-container matColumnDef="implantacao">
                <th mat-header-cell *matHeaderCellDef scope="col" class="numero">Implantação</th>
                <td mat-cell *matCellDef="let s" class="numero">{{ moeda(s.valorImplantacao) }}</td>
              </ng-container>
              <ng-container matColumnDef="situacao">
                <th mat-header-cell *matHeaderCellDef scope="col">Situação</th>
                <td mat-cell *matCellDef="let s"><span [class]="s.ativo ? 'badge ok' : 'badge'">{{ s.ativo ? 'Disponível' : 'Fora de linha' }}</span></td>
              </ng-container>
              <tr mat-header-row *matHeaderRowDef="colunas"></tr>
              <tr mat-row *matRowDef="let s; columns: colunas" [class.inativo]="!s.ativo"></tr>
            </table>
          </div>
        }
      }
    }
  `,
  styles: `
    .topo { display: flex; gap: 16px; align-items: flex-start; justify-content: space-between; flex-wrap: wrap; margin-bottom: 16px; }
    .mudo { color: var(--ink-2); margin: 0; flex: 1 1 320px; }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; }
    .vazio { text-align: center; color: var(--ink-2); }
    .nome { all: unset; cursor: pointer; font-weight: 600; color: var(--ink); }
    .nome:hover { text-decoration: underline; }
    .nome:focus-visible { outline: 2px solid var(--brand-dark); outline-offset: 2px; border-radius: 4px; }
    .codigo { display: block; color: var(--ink-2); font-size: .75rem; font-family: ui-monospace, monospace; }
    .numero { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
    tr.inativo td { color: var(--ink-2); }
  `,
})
export class Servicos {
  private readonly api = inject(CatalogoApi);
  private readonly dialogo = inject(MatDialog);
  private readonly aviso = inject(MatSnackBar);
  protected readonly servicos = signal<ServicoDoCatalogo[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly cobranca: Record<string, string> = COBRANCA_SERVICO;
  protected readonly moeda = formatarMoeda;
  protected readonly colunas = ['nome', 'cobranca', 'mensal', 'implantacao', 'situacao'];

  constructor() {
    this.carregar();
  }

  protected novo(): void {
    this.abrir({ servico: null, gravar: (d) => this.api.criar(d) }, 'Serviço cadastrado.');
  }

  protected editar(s: ServicoDoCatalogo): void {
    this.abrir({ servico: s, gravar: (d) => this.api.atualizar(s, d) }, 'Serviço atualizado.');
  }

  private async abrir(data: DadosDialogo, mensagem: string): Promise<void> {
    const r = await firstValueFrom(this.dialogo.open(DialogoServico, { data, width: '640px', maxWidth: '95vw' }).afterClosed());
    if (r) {
      this.aviso.open(mensagem);
      this.carregar();
    }
  }

  private carregar(): void {
    this.api.listar().subscribe({
      next: (l) => {
        this.servicos.set(l);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
