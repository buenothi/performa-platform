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
  ConfiguracaoNfse,
  MOMENTOS_DA_NOTA,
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
    <h2 mat-dialog-title>{{ d.parcial ? 'Receber uma parte' : 'Registrar recebimento' }}</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        <p class="info">{{ d.cobranca.empresaNome }} · {{ d.cobranca.descricao }} · {{ moeda(d.cobranca.valor) }}, vence {{ data(d.cobranca.vencimento) }}</p>
        @if (d.cobranca.valorBaixado > 0) { <p class="info">Já recebido: {{ moeda(d.cobranca.valorBaixado) }}. Falta {{ moeda(d.cobranca.saldo) }}.</p> }
        @if (d.parcial) { <p class="info">A cobrança continua em aberto pelo saldo. Use quando o cliente pagou só uma parte (acordo, pagamento a menor).</p> }
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
        <div class="linha">
          <mat-form-field>
            <mat-label>Data do recebimento</mat-label>
            <input matInput type="date" formControlName="data" required />
          </mat-form-field>
          <mat-form-field>
            <mat-label>Valor recebido (R$)</mat-label>
            <input matInput type="number" min="0.01" step="0.01" formControlName="valorRecebido" required />
            <mat-hint>{{ d.parcial ? 'Menor que o saldo' : 'Com juros e multa, se houve' }}</mat-hint>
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
  protected readonly d = inject<{ cobranca: Cobranca; contas: Conta[]; parcial?: boolean }>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoReceber, Cobranca>>(MatDialogRef);
  private readonly api = inject(FinanceiroApi);
  protected readonly bancos = contasLancaveis(this.d.contas).filter((c) => c.disponibilidade);
  protected readonly moeda = formatarMoeda;
  protected readonly data = dataBr;
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    data: [dataIso(), Validators.required],
    valorRecebido: [(this.d.parcial ? null : this.d.cobranca.saldo ?? this.d.cobranca.valor) as number | null, [Validators.required, Validators.min(0.01)]],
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
    const r = { data: v.data, valorRecebido: Number(v.valorRecebido), tarifa: v.tarifa ? Number(v.tarifa) : null, contaId: v.contaId };
    (this.d.parcial ? this.api.receberParcial(this.d.cobranca.id, r) : this.api.receber(this.d.cobranca.id, r))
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

/**
 * Regras da NFS-e. A nota sai pela conta do Asaas, que já sabe se emite na Prefeitura de São Paulo (Nota Fiscal
 * Paulistana, para Lucro Presumido ou Real) ou no Emissor Nacional (Simples Nacional desde 01/11/2026 e MEI).
 */
@Component({
  selector: 'app-dialogo-nfse',
  imports: [ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Regras da NFS-e</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        <p class="info">
          A nota sai pelo Asaas, na prefeitura cadastrada lá (Minha conta > Notas fiscais). Em São Paulo, Lucro Presumido ou
          Real emite na Nota Fiscal Paulistana; Simples Nacional (desde 01/11/2026) e MEI emitem no Emissor Nacional.
          {{ d.emissorConfigurado ? '' : 'O Asaas ainda não está ligado em Configurações > Integrações: nenhuma nota sai até lá.' }}
        </p>
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
        <mat-checkbox formControlName="ativa">Emitir notas automaticamente</mat-checkbox>
        <div class="linha">
          <mat-form-field>
            <mat-label>Quando emitir</mat-label>
            <mat-select formControlName="emitirQuando">
              @for (m of momentos; track m[0]) { <mat-option [value]="m[0]">{{ m[1] }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>A partir da competência</mat-label>
            <input matInput type="date" formControlName="emitirDesde" required />
            <mat-hint>Cobranças anteriores não ganham nota automática</mat-hint>
          </mat-form-field>
        </div>
        <div class="linha">
          <mat-form-field>
            <mat-label>Código do serviço</mat-label>
            <input matInput formControlName="servicoMunicipalCodigo" maxlength="30" />
            <mat-hint>Ex.: 01.07 (suporte técnico em informática)</mat-hint>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Id do serviço na lista do Asaas</mat-label>
            <input matInput formControlName="servicoMunicipalId" maxlength="60" />
            <mat-hint>Se a prefeitura tiver lista</mat-hint>
          </mat-form-field>
        </div>
        <mat-form-field class="campo">
          <mat-label>Nome do serviço</mat-label>
          <input matInput formControlName="servicoMunicipalNome" maxlength="300" />
        </mat-form-field>
        <mat-form-field class="campo">
          <mat-label>Texto da nota</mat-label>
          <textarea matInput rows="2" formControlName="descricaoServico" required maxlength="1000"></textarea>
          <mat-hint>Pode usar {{ variaveis }}</mat-hint>
        </mat-form-field>
        <mat-form-field class="campo">
          <mat-label>Observações</mat-label>
          <textarea matInput rows="2" formControlName="observacoes" maxlength="1000"></textarea>
        </mat-form-field>
        <div class="linha">
          <mat-form-field><mat-label>ISS (%)</mat-label><input matInput type="number" min="0" max="5" step="0.01" formControlName="iss" /><mat-hint>São Paulo: 2% a 5%</mat-hint></mat-form-field>
          <mat-form-field><mat-label>PIS (%)</mat-label><input matInput type="number" min="0" step="0.01" formControlName="pis" /></mat-form-field>
          <mat-form-field><mat-label>COFINS (%)</mat-label><input matInput type="number" min="0" step="0.01" formControlName="cofins" /></mat-form-field>
        </div>
        <div class="linha">
          <mat-form-field><mat-label>CSLL (%)</mat-label><input matInput type="number" min="0" step="0.01" formControlName="csll" /></mat-form-field>
          <mat-form-field><mat-label>IR (%)</mat-label><input matInput type="number" min="0" step="0.01" formControlName="ir" /></mat-form-field>
          <mat-form-field><mat-label>INSS (%)</mat-label><input matInput type="number" min="0" step="0.01" formControlName="inss" /></mat-form-field>
        </div>
        <p class="info">Reforma tributária (IBS/CBS): preencha conforme a orientação do contador.</p>
        <div class="linha">
          <mat-form-field><mat-label>Código NBS</mat-label><input matInput formControlName="nbsCodigo" maxlength="20" /></mat-form-field>
          <mat-form-field><mat-label>Situação tributária</mat-label><input matInput formControlName="situacaoTributaria" maxlength="10" /></mat-form-field>
        </div>
        <div class="linha">
          <mat-form-field><mat-label>Classificação tributária</mat-label><input matInput formControlName="classificacaoTributaria" maxlength="20" /></mat-form-field>
          <mat-form-field><mat-label>Indicador da operação</mat-label><input matInput formControlName="indicadorOperacao" maxlength="10" /></mat-form-field>
        </div>
        <mat-checkbox formControlName="provisionarTributos">Lançar a provisão dos tributos quando a nota for autorizada</mat-checkbox>
        @if (form.controls.provisionarTributos.value) {
          <mat-form-field class="campo">
            <mat-label>Alíquota provisionada (%)</mat-label>
            <input matInput type="number" min="0.01" max="100" step="0.01" formControlName="aliquotaProvisao" />
            <mat-hint>No Simples, a alíquota efetiva do DAS</mat-hint>
          </mat-form-field>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="enviando()">{{ enviando() ? 'Salvando…' : 'Salvar' }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: ESTILO + ' mat-checkbox { display: block; margin-top: 12px; }',
})
export class DialogoNfse {
  protected readonly d = inject<ConfiguracaoNfse>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoNfse, ConfiguracaoNfse>>(MatDialogRef);
  private readonly api = inject(FinanceiroApi);
  protected readonly momentos = opcoes(MOMENTOS_DA_NOTA);
  protected readonly variaveis = '{{descricao}}, {{competencia}}, {{contrato}} e {{empresa}}';
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    ativa: [this.d.ativa],
    emitirQuando: [this.d.emitirQuando],
    emitirDesde: [this.d.emitirDesde, Validators.required],
    servicoMunicipalCodigo: [this.d.servicoMunicipalCodigo],
    servicoMunicipalId: [this.d.servicoMunicipalId],
    servicoMunicipalNome: [this.d.servicoMunicipalNome],
    descricaoServico: [this.d.descricaoServico, Validators.required],
    observacoes: [this.d.observacoes],
    iss: [this.d.iss],
    pis: [this.d.pis],
    cofins: [this.d.cofins],
    csll: [this.d.csll],
    ir: [this.d.ir],
    inss: [this.d.inss],
    nbsCodigo: [this.d.nbsCodigo],
    situacaoTributaria: [this.d.situacaoTributaria],
    classificacaoTributaria: [this.d.classificacaoTributaria],
    indicadorOperacao: [this.d.indicadorOperacao],
    provisionarTributos: [this.d.provisionarTributos],
    aliquotaProvisao: [this.d.aliquotaProvisao],
  });

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const vazio = (s: string | null) => (s && s.trim() ? s.trim() : null);
    this.enviando.set(true);
    this.api
      .salvarConfiguracaoNfse({
        ...this.d,
        ...v,
        servicoMunicipalCodigo: vazio(v.servicoMunicipalCodigo),
        servicoMunicipalId: vazio(v.servicoMunicipalId),
        servicoMunicipalNome: vazio(v.servicoMunicipalNome),
        observacoes: vazio(v.observacoes),
        nbsCodigo: vazio(v.nbsCodigo),
        situacaoTributaria: vazio(v.situacaoTributaria),
        classificacaoTributaria: vazio(v.classificacaoTributaria),
        indicadorOperacao: vazio(v.indicadorOperacao),
      })
      .subscribe({
        next: (c) => this.ref.close(c),
        error: (e) => {
          this.enviando.set(false);
          this.erro.set(mensagemDeErro(e, 'Não foi possível salvar as regras da NFS-e.'));
        },
      });
  }
}
