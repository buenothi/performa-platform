import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import {
  Cobranca,
  ConfiguracaoFinanceira,
  Conta,
  Empresa,
  EmpresasApi,
  FORMAS,
  FinanceiroApi,
  FormaDePagamento,
  contasLancaveis,
  dataBr,
  dataIso,
  formatarMoeda,
  mensagemDeErro,
  opcoes,
} from '@performa/shared';

const ESTILO = `
  .campo { width: 100%; margin-top: 16px; }
  .linha { display: flex; gap: 16px 12px; flex-wrap: wrap; margin-top: 16px; }
  .linha mat-form-field { flex: 1 1 160px; }
  .info { margin: 0 0 12px; color: var(--ink-2); }
`;

/** Cobrança avulsa: serviço fora do contrato, visita técnica, reembolso. */
@Component({
  selector: 'app-dialogo-cobranca',
  imports: [ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Nova cobrança avulsa</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        <p class="info">As mensalidades e implantações dos contratos nascem sozinhas; use esta para o que fica fora deles.</p>
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
        <mat-form-field class="campo">
          <mat-label>Cliente</mat-label>
          <mat-select formControlName="empresaId" required>
            @for (e of empresas(); track e.id) { <mat-option [value]="e.id">{{ e.razaoSocial }}</mat-option> }
          </mat-select>
          <mat-error>Escolha o cliente.</mat-error>
        </mat-form-field>
        <mat-form-field class="campo">
          <mat-label>Descrição</mat-label>
          <input matInput formControlName="descricao" maxlength="300" required />
          <mat-error>Descreva a cobrança.</mat-error>
        </mat-form-field>
        <div class="linha">
          <mat-form-field>
            <mat-label>Valor (R$)</mat-label>
            <input matInput type="number" min="0.01" step="0.01" formControlName="valor" required />
            <mat-error>Informe o valor.</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Vencimento</mat-label>
            <input matInput type="date" formControlName="vencimento" required />
          </mat-form-field>
        </div>
        <div class="linha">
          <mat-form-field>
            <mat-label>Conta de receita</mat-label>
            <mat-select formControlName="contaReceitaId">
              <mat-option [value]="null">Outros serviços (padrão)</mat-option>
              @for (c of receitas; track c.id) { <mat-option [value]="c.id">{{ c.codigo }} - {{ c.nome }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Forma de pagamento</mat-label>
            <mat-select formControlName="forma">
              @for (f of formas; track f[0]) { <mat-option [value]="f[0]">{{ f[1] }}</mat-option> }
            </mat-select>
          </mat-form-field>
        </div>
        @if (d.bancoConfigurado) {
          <mat-checkbox formControlName="enviarAoBanco">Enviar ao Asaas (o cliente recebe por e-mail)</mat-checkbox>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="enviando()">{{ enviando() ? 'Salvando…' : 'Criar cobrança' }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: ESTILO,
})
export class DialogoCobranca {
  protected readonly d = inject<{ contas: Conta[]; bancoConfigurado: boolean }>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoCobranca, Cobranca>>(MatDialogRef);
  private readonly api = inject(FinanceiroApi);
  protected readonly empresas = signal<Empresa[]>([]);
  protected readonly receitas = contasLancaveis(this.d.contas, ['RECEITA']);
  protected readonly formas = opcoes(FORMAS);
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    empresaId: ['', Validators.required],
    descricao: ['', Validators.required],
    valor: [null as number | null, [Validators.required, Validators.min(0.01)]],
    vencimento: [dataIso(new Date(Date.now() + 7 * 86_400_000)), Validators.required],
    contaReceitaId: [null as string | null],
    forma: ['INDEFINIDA' as FormaDePagamento],
    enviarAoBanco: [this.d.bancoConfigurado],
  });

  constructor() {
    inject(EmpresasApi).listar().subscribe((l) => this.empresas.set(l));
  }

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.enviando.set(true);
    this.erro.set(null);
    this.api
      .criarCobranca({ ...v, valor: Number(v.valor), competencia: null, enviarAoBanco: v.enviarAoBanco && this.d.bancoConfigurado })
      .subscribe({
        next: (c) => this.ref.close(c),
        error: (e) => {
          this.enviando.set(false);
          this.erro.set(mensagemDeErro(e, 'Não foi possível criar a cobrança.'));
        },
      });
  }
}

/** Baixa à mão: Pix na conta, transferência, dinheiro. Com juros, o excedente vai para receita financeira. */
@Component({
  selector: 'app-dialogo-receber',
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Registrar recebimento</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        <p class="info">{{ d.cobranca.empresaNome }} · {{ d.cobranca.descricao }} · {{ moeda(d.cobranca.valor) }}, vence {{ data(d.cobranca.vencimento) }}</p>
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
        <div class="linha">
          <mat-form-field>
            <mat-label>Data do recebimento</mat-label>
            <input matInput type="date" formControlName="data" required />
          </mat-form-field>
          <mat-form-field>
            <mat-label>Valor recebido (R$)</mat-label>
            <input matInput type="number" min="0.01" step="0.01" formControlName="valorRecebido" required />
            <mat-hint>Com juros e multa, se houve</mat-hint>
          </mat-form-field>
        </div>
        <div class="linha">
          <mat-form-field>
            <mat-label>Entrou em</mat-label>
            <mat-select formControlName="contaId">
              <mat-option [value]="null">{{ d.cobranca.gateway === 'ASAAS' ? 'Conta de cobrança (padrão)' : 'Banco padrão' }}</mat-option>
              @for (c of bancos; track c.id) { <mat-option [value]="c.id">{{ c.codigo }} - {{ c.nome }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Tarifa do banco (R$)</mat-label>
            <input matInput type="number" min="0" step="0.01" formControlName="tarifa" />
          </mat-form-field>
        </div>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="enviando()">{{ enviando() ? 'Salvando…' : 'Registrar' }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: ESTILO,
})
export class DialogoReceber {
  protected readonly d = inject<{ cobranca: Cobranca; contas: Conta[] }>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoReceber, Cobranca>>(MatDialogRef);
  private readonly api = inject(FinanceiroApi);
  protected readonly bancos = contasLancaveis(this.d.contas).filter((c) => c.disponibilidade);
  protected readonly moeda = formatarMoeda;
  protected readonly data = dataBr;
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    data: [dataIso(), Validators.required],
    valorRecebido: [this.d.cobranca.valor as number | null, [Validators.required, Validators.min(0.01)]],
    contaId: [null as string | null],
    tarifa: [null as number | null],
  });

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.enviando.set(true);
    this.api
      .receber(this.d.cobranca.id, { data: v.data, valorRecebido: Number(v.valorRecebido), tarifa: v.tarifa ? Number(v.tarifa) : null, contaId: v.contaId })
      .subscribe({
        next: (c) => this.ref.close(c),
        error: (e) => {
          this.enviando.set(false);
          this.erro.set(mensagemDeErro(e, 'Não foi possível registrar o recebimento.'));
        },
      });
  }
}

/** Regras do faturamento automático. */
@Component({
  selector: 'app-dialogo-regras',
  imports: [ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Regras do faturamento</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        <p class="info">
          Todo dia, cada contrato ativo ganha a cobrança do mês alguns dias antes do vencimento, e a implantação na primeira.
          {{ d.bancoConfigurado ? 'O Asaas está ligado: as cobranças vão para lá e o cliente recebe por e-mail.' : 'O Asaas ainda não está ligado (Configurações > Integrações): as cobranças ficam para baixa à mão.' }}
        </p>
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
        <div class="linha">
          <mat-form-field>
            <mat-label>Dia do vencimento</mat-label>
            <input matInput type="number" min="1" max="28" formControlName="diaVencimento" required />
            <mat-hint>De 1 a 28</mat-hint>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Gerar com antecedência de (dias)</mat-label>
            <input matInput type="number" min="0" max="30" formControlName="antecedenciaDias" required />
          </mat-form-field>
        </div>
        <div class="linha">
          <mat-form-field>
            <mat-label>Multa por atraso (%)</mat-label>
            <input matInput type="number" min="0" max="2" step="0.01" formControlName="multaPercentual" />
            <mat-hint>Até 2%</mat-hint>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Juros ao mês (%)</mat-label>
            <input matInput type="number" min="0" max="1" step="0.01" formControlName="jurosMensal" />
            <mat-hint>Até 1%</mat-hint>
          </mat-form-field>
        </div>
        <div class="linha">
          <mat-form-field>
            <mat-label>Forma de pagamento</mat-label>
            <mat-select formControlName="forma">
              @for (f of formas; track f[0]) { <mat-option [value]="f[0]">{{ f[1] }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Faturar a partir de</mat-label>
            <input matInput type="date" formControlName="faturarDesde" required />
            <mat-hint>Meses anteriores não são cobrados</mat-hint>
          </mat-form-field>
        </div>
        <mat-checkbox formControlName="envioAutomatico">Enviar ao banco de cobrança automaticamente</mat-checkbox>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="enviando()">{{ enviando() ? 'Salvando…' : 'Salvar' }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: ESTILO,
})
export class DialogoRegras {
  protected readonly d = inject<ConfiguracaoFinanceira>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoRegras, ConfiguracaoFinanceira>>(MatDialogRef);
  private readonly api = inject(FinanceiroApi);
  protected readonly formas = opcoes(FORMAS);
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    diaVencimento: [this.d.diaVencimento, [Validators.required, Validators.min(1), Validators.max(28)]],
    antecedenciaDias: [this.d.antecedenciaDias, [Validators.required, Validators.min(0), Validators.max(30)]],
    multaPercentual: [this.d.multaPercentual],
    jurosMensal: [this.d.jurosMensal],
    forma: [this.d.forma],
    faturarDesde: [this.d.faturarDesde, Validators.required],
    envioAutomatico: [this.d.envioAutomatico],
  });

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.enviando.set(true);
    this.api.salvarConfiguracao({ ...this.d, ...this.form.getRawValue() }).subscribe({
      next: (c) => this.ref.close(c),
      error: (e) => {
        this.enviando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível salvar as regras.'));
      },
    });
  }
}
