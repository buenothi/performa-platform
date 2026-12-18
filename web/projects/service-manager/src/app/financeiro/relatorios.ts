import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ActivatedRoute, Router } from '@angular/router';
import { Observable } from 'rxjs';
import {
  Balancete,
  Balanco,
  Conta,
  Dre,
  FinanceiroApi,
  FluxoDeCaixa,
  LinhaDoBalanco,
  RELATORIOS,
  Razao,
  TipoDeRelatorio,
  baixarArquivo,
  csv,
  dataBr,
  formatarMoeda,
  mensagemDeErro,
  mesDe,
  opcoes,
} from '@performa/shared';

type Resultado =
  | { tipo: 'livro-caixa' | 'razao'; r: Razao; conta: Conta | null }
  | { tipo: 'balancete'; r: Balancete }
  | { tipo: 'balanco'; r: Balanco }
  | { tipo: 'dre'; r: Dre }
  | { tipo: 'fluxo-de-caixa'; r: FluxoDeCaixa };

/** Livros e demonstrações: livro-caixa, razão, balancete, balanço, DRE e fluxo de caixa, com impressão e CSV. */
@Component({
  selector: 'app-relatorios-financeiros',
  imports: [NgTemplateOutlet, ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form class="barra nao-imprime" [formGroup]="form" (ngSubmit)="gerar()">
      <mat-form-field class="tipo">
        <mat-label>Relatório</mat-label>
        <mat-select formControlName="tipo">
          @for (t of tipos; track t[0]) { <mat-option [value]="t[0]">{{ t[1] }}</mat-option> }
        </mat-select>
      </mat-form-field>
      @if (form.controls.tipo.value !== 'balanco') {
        <mat-form-field><mat-label>De</mat-label><input matInput type="date" formControlName="de" /></mat-form-field>
      }
      <mat-form-field><mat-label>{{ form.controls.tipo.value === 'balanco' ? 'Posição em' : 'Até' }}</mat-label><input matInput type="date" formControlName="ate" /></mat-form-field>
      @if (form.controls.tipo.value === 'razao' || form.controls.tipo.value === 'livro-caixa') {
        <mat-form-field class="conta">
          <mat-label>Conta</mat-label>
          <mat-select formControlName="conta">
            @if (form.controls.tipo.value === 'livro-caixa') { <mat-option value="">Caixa e bancos (consolidado)</mat-option> }
            @for (c of contasDoTipo(); track c.id) { <mat-option [value]="c.id">{{ c.codigo }} - {{ c.nome }}</mat-option> }
          </mat-select>
        </mat-form-field>
      }
      @if (form.controls.tipo.value === 'balancete') {
        <mat-checkbox formControlName="comZeradas">Mostrar contas zeradas</mat-checkbox>
      }
      <button mat-flat-button type="submit" [disabled]="carregando()">{{ carregando() ? 'Gerando…' : 'Gerar' }}</button>
      @if (resultado()) {
        <button mat-stroked-button type="button" (click)="imprimir()">Imprimir ou salvar PDF</button>
        <button mat-stroked-button type="button" (click)="exportar()">Baixar CSV</button>
      }
    </form>
    @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }

    @if (resultado(); as res) {
      <article class="cartao relatorio">
        <header>
          <h2>{{ titulo(res) }}</h2>
          <p class="sub">{{ periodo(res) }}</p>
        </header>
        @switch (res.tipo) {
          @case ('livro-caixa') { <ng-container *ngTemplateOutlet="razao; context: { $implicit: $any(res).r }" /> }
          @case ('razao') { <ng-container *ngTemplateOutlet="razao; context: { $implicit: $any(res).r }" /> }
          @case ('balancete') {
            @let b = $any(res).r;
            <table>
              <thead><tr><th scope="col">Conta</th><th scope="col" class="valor">Saldo anterior</th><th scope="col" class="valor">Débitos</th><th scope="col" class="valor">Créditos</th><th scope="col" class="valor">Saldo atual</th></tr></thead>
              <tbody>
                @for (l of b.linhas; track l.contaId) {
                  <tr [class.sintetica]="l.tipo === 'SINTETICA'">
                    <td [style.padding-left.px]="6 + (l.nivel - 1) * 16">{{ l.codigo }} {{ l.nome }}</td>
                    <td class="valor">{{ saldo(l.saldoAnterior, l.natureza) }}</td>
                    <td class="valor">{{ moeda(l.debitos) }}</td>
                    <td class="valor">{{ moeda(l.creditos) }}</td>
                    <td class="valor">{{ saldo(l.saldoAtual, l.natureza) }}</td>
                  </tr>
                }
              </tbody>
              <tfoot><tr><th scope="row">Totais</th><td></td><td class="valor">{{ moeda(b.totalDebitos) }}</td><td class="valor">{{ moeda(b.totalCreditos) }}</td><td></td></tr></tfoot>
            </table>
            <p [class]="b.fechado ? 'ok' : 'ruim'">{{ b.fechado ? 'Débitos e créditos conferem.' : 'Débitos e créditos não conferem: fale com o suporte.' }}</p>
          }
          @case ('balanco') {
            @let b = $any(res).r;
            <div class="colunas">
              <section>
                <h3>Ativo</h3>
                <ng-container *ngTemplateOutlet="linhasBalanco; context: { $implicit: b.ativo }" />
                <p class="total"><span>Total do ativo</span><span>{{ moeda(b.totalAtivo) }}</span></p>
              </section>
              <section>
                <h3>Passivo</h3>
                <ng-container *ngTemplateOutlet="linhasBalanco; context: { $implicit: b.passivo }" />
                <p class="total"><span>Total do passivo</span><span>{{ moeda(b.totalPassivo) }}</span></p>
                <h3>Patrimônio líquido</h3>
                <ng-container *ngTemplateOutlet="linhasBalanco; context: { $implicit: b.patrimonioLiquido }" />
                <p class="linha-b"><span>Resultado do período (ainda não apropriado)</span><span>{{ moeda(b.resultadoDoPeriodo) }}</span></p>
                <p class="total"><span>Total do patrimônio líquido</span><span>{{ moeda(b.totalPatrimonioLiquido) }}</span></p>
                <p class="total"><span>Passivo + patrimônio líquido</span><span>{{ moeda(b.totalPassivoEPatrimonio) }}</span></p>
              </section>
            </div>
            <p [class]="b.fechado ? 'ok' : 'ruim'">{{ b.fechado ? 'Ativo igual a passivo + patrimônio líquido.' : 'O balanço não fecha: fale com o suporte.' }}</p>
          }
          @case ('dre') {
            @let d = $any(res).r;
            <table class="dre">
              <tbody>
                @for (s of d.secoes; track s.classe) {
                  <tr class="secao"><th scope="row">{{ s.rotulo }}</th><td class="valor">{{ moeda(s.total) }}</td></tr>
                  @for (c of s.contas; track c.contaId) { <tr class="detalhe"><td>{{ c.codigo }} {{ c.nome }}</td><td class="valor">{{ moeda(c.valor) }}</td></tr> }
                  @if (s.classe === 'DEDUCAO') { <tr class="subtotal"><th scope="row">= Receita operacional líquida</th><td class="valor">{{ moeda(d.receitaLiquida) }}</td></tr> }
                  @if (s.classe === 'CUSTO') { <tr class="subtotal"><th scope="row">= Lucro bruto</th><td class="valor">{{ moeda(d.lucroBruto) }}</td></tr> }
                  @if (s.classe === 'OUTRAS_DESPESAS') { <tr class="subtotal"><th scope="row">= Resultado operacional</th><td class="valor">{{ moeda(d.resultadoOperacional) }}</td></tr> }
                  @if (s.classe === 'DESPESA_FINANCEIRA') { <tr class="subtotal"><th scope="row">= Resultado antes do IRPJ e da CSLL</th><td class="valor">{{ moeda(d.resultadoAntesDosTributos) }}</td></tr> }
                }
              </tbody>
              <tfoot><tr><th scope="row">= Resultado líquido do período</th><td class="valor" [class.ruim]="d.resultadoLiquido < 0">{{ moeda(d.resultadoLiquido) }}</td></tr></tfoot>
            </table>
          }
          @case ('fluxo-de-caixa') {
            @let f = $any(res).r;
            <table>
              <tbody>
                <tr class="secao"><th scope="row">Saldo inicial de caixa e bancos</th><td class="valor">{{ moeda(f.saldoInicial) }}</td></tr>
                @for (a of f.atividades; track a.atividade) {
                  <tr class="secao"><th scope="row">{{ a.rotulo }}</th><td class="valor">{{ moeda(a.liquido) }}</td></tr>
                  @for (i of a.entradas; track i.contaId) { <tr class="detalhe"><td>(+) {{ i.codigo }} {{ i.nome }}</td><td class="valor">{{ moeda(i.valor) }}</td></tr> }
                  @for (i of a.saidas; track i.contaId) { <tr class="detalhe"><td>(−) {{ i.codigo }} {{ i.nome }}</td><td class="valor">{{ moeda(-i.valor) }}</td></tr> }
                }
                <tr class="subtotal"><th scope="row">Variação do caixa</th><td class="valor">{{ moeda(f.variacao) }}</td></tr>
              </tbody>
              <tfoot><tr><th scope="row">Saldo final de caixa e bancos</th><td class="valor">{{ moeda(f.saldoFinal) }}</td></tr></tfoot>
            </table>
            @if (f.meses.length > 1) {
              <h3>Mês a mês</h3>
              <table>
                <thead><tr><th scope="col">Mês</th><th scope="col" class="valor">Entradas</th><th scope="col" class="valor">Saídas</th><th scope="col" class="valor">Saldo no fim</th></tr></thead>
                <tbody>@for (m of f.meses; track m.mes) { <tr><td>{{ m.mes }}</td><td class="valor">{{ moeda(m.entradas) }}</td><td class="valor">{{ moeda(m.saidas) }}</td><td class="valor">{{ moeda(m.saldoFinal) }}</td></tr> }</tbody>
              </table>
            }
          }
        }
      </article>
    }

    <ng-template #razao let-r>
      <table>
        <thead><tr><th scope="col">Data</th><th scope="col">Nº</th><th scope="col">Histórico</th><th scope="col">Contrapartida</th><th scope="col" class="valor">{{ r.natureza === 'DEVEDORA' ? 'Entrada' : 'Débito' }}</th><th scope="col" class="valor">{{ r.natureza === 'DEVEDORA' ? 'Saída' : 'Crédito' }}</th><th scope="col" class="valor">Saldo</th></tr></thead>
        <tbody>
          <tr class="secao"><td colspan="6">Saldo anterior</td><td class="valor">{{ moeda(r.saldoInicial) }}</td></tr>
          @for (l of r.linhas; track l.lancamentoId) {
            <tr><td>{{ data(l.data) }}</td><td>{{ l.numero }}</td><td>{{ l.historico }}{{ l.documento ? ' · ' + l.documento : '' }}</td><td class="sub">{{ l.contrapartida }}</td>
              <td class="valor">{{ l.entrada ? moeda(l.entrada) : '' }}</td><td class="valor">{{ l.saida ? moeda(l.saida) : '' }}</td><td class="valor">{{ moeda(l.saldo) }}</td></tr>
          } @empty { <tr><td colspan="7" class="sub">Sem movimento no período.</td></tr> }
        </tbody>
        <tfoot><tr><th scope="row" colspan="4">Totais e saldo final</th><td class="valor">{{ moeda(r.totalEntradas) }}</td><td class="valor">{{ moeda(r.totalSaidas) }}</td><td class="valor">{{ moeda(r.saldoFinal) }}</td></tr></tfoot>
      </table>
    </ng-template>

    <ng-template #linhasBalanco let-linhas>
      @for (l of $any(linhas); track l.contaId) {
        <p class="linha-b" [class.sintetica]="l.tipo === 'SINTETICA'" [style.padding-left.px]="(l.nivel - 1) * 14"><span>{{ l.codigo }} {{ l.nome }}</span><span>{{ moeda(l.valor) }}</span></p>
      }
    </ng-template>
  `,
  styles: `
    .barra { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; margin-bottom: 12px; }
    .barra mat-form-field { width: 160px; }
    .barra .tipo { width: 230px; }
    .barra .conta { width: 300px; }
    .relatorio { overflow-x: auto; }
    header h2 { margin: 0; }
    .sub { color: var(--ink-2); }
    table { width: 100%; border-collapse: collapse; margin: 12px 0; }
    th, td { padding: 6px 8px; text-align: left; border-bottom: 1px solid var(--line); }
    .valor { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
    .sintetica { font-weight: 600; }
    .secao th, .secao td { font-weight: 600; background: var(--bg-alt); }
    .detalhe td:first-child { padding-left: 28px; color: var(--ink-2); }
    .subtotal th, .subtotal td, tfoot th, tfoot td { font-weight: 700; }
    .colunas { display: grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap: 24px; }
    h3 { margin: 16px 0 4px; font-size: 1rem; }
    .linha-b, .total { display: flex; justify-content: space-between; gap: 12px; margin: 0; padding: 4px 0; border-bottom: 1px solid var(--line); font-variant-numeric: tabular-nums; }
    .total { font-weight: 700; }
    .ok { color: var(--ok); }
    .ruim { color: var(--perigo); }
    @media print {
      .nao-imprime { display: none !important; }
      .relatorio { border: 0; padding: 0; }
    }
  `,
})
export class RelatoriosFinanceiros {
  private readonly api = inject(FinanceiroApi);
  private readonly router = inject(Router);
  private readonly rota = inject(ActivatedRoute);
  protected readonly tipos = opcoes(RELATORIOS);
  protected readonly moeda = formatarMoeda;
  protected readonly data = dataBr;
  protected readonly resultado = signal<Resultado | null>(null);
  protected readonly carregando = signal(false);
  protected readonly erro = signal<string | null>(null);
  private readonly contas = signal<Conta[]>([]);
  private readonly q = this.rota.snapshot.queryParamMap;
  protected readonly form = inject(FormBuilder).nonNullable.group({
    tipo: ((this.q.get('tipo') as TipoDeRelatorio) || 'livro-caixa') as TipoDeRelatorio,
    de: this.q.get('de') || mesDe().de,
    ate: this.q.get('ate') || mesDe().ate,
    conta: this.q.get('conta') || '',
    comZeradas: false,
  });

  constructor() {
    this.api.contas().subscribe((c) => {
      this.contas.set(c);
      // Na carga só busca: navegar aqui (replaceUrl) confunde o menu (ver PR 17).
      if (this.form.controls.tipo.value !== 'razao' || this.form.controls.conta.value) this.buscar();
    });
  }

  protected contasDoTipo(): Conta[] {
    return this.form.controls.tipo.value === 'livro-caixa'
      ? this.contas().filter((c) => c.disponibilidade)
      : this.contas();
  }

  /** Gera e guarda a escolha no endereço, para o link abrir o mesmo relatório. */
  protected gerar(): void {
    const v = this.form.getRawValue();
    if (v.tipo === 'razao' && !v.conta) {
      this.erro.set('Escolha a conta do razão.');
      return;
    }
    this.router.navigate([], { queryParams: { tipo: v.tipo, de: v.de, ate: v.ate, conta: v.conta || null }, replaceUrl: true });
    this.buscar();
  }

  private buscar(): void {
    const v = this.form.getRawValue();
    this.erro.set(null);
    this.carregando.set(true);
    const conta = this.contas().find((c) => c.id === v.conta) ?? null;
    const pedido: Observable<Resultado['r']> = {
      'livro-caixa': () => this.api.livroCaixa(v.de, v.ate, v.conta || null),
      razao: () => this.api.razao(v.conta, v.de, v.ate),
      balancete: () => this.api.balancete(v.de, v.ate, v.comZeradas),
      balanco: () => this.api.balanco(v.ate),
      dre: () => this.api.dre(v.de, v.ate),
      'fluxo-de-caixa': () => this.api.fluxoDeCaixa(v.de, v.ate),
    }[v.tipo]() as Observable<Resultado['r']>;
    pedido.subscribe({
      next: (r) => {
        this.resultado.set({ tipo: v.tipo, r, conta } as Resultado);
        this.carregando.set(false);
      },
      error: (e) => {
        this.carregando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível gerar o relatório.'));
      },
    });
  }

  protected titulo(res: Resultado): string {
    if (res.tipo === 'razao') return `Razão · ${res.conta?.codigo} ${res.conta?.nome}`;
    if (res.tipo === 'livro-caixa') return res.conta ? `Livro-caixa · ${res.conta.nome}` : 'Livro-caixa';
    return RELATORIOS[res.tipo];
  }

  protected periodo(res: Resultado): string {
    return res.tipo === 'balanco' ? `Posição em ${dataBr(res.r.ate)}` : `De ${dataBr(res.r.de)} a ${dataBr(res.r.ate)}`;
  }

  /** Saldo com o indicador D/C (negativo = saldo invertido). */
  protected saldo(v: number, natureza: string): string {
    if (v === 0) return formatarMoeda(0);
    const lado = (v > 0) === (natureza === 'DEVEDORA') ? 'D' : 'C';
    return `${formatarMoeda(Math.abs(v))} ${lado}`;
  }

  protected imprimir(): void {
    window.print();
  }

  protected exportar(): void {
    const res = this.resultado();
    if (!res) return;
    const nome = `${res.tipo}-${this.form.controls.de.value}-a-${this.form.controls.ate.value}.csv`;
    switch (res.tipo) {
      case 'livro-caixa':
      case 'razao':
        baixarArquivo(nome, csv(['Data', 'Nº', 'Histórico', 'Documento', 'Contrapartida', 'Entrada/Débito', 'Saída/Crédito', 'Saldo'], [
          ['', '', 'Saldo anterior', '', '', null, null, res.r.saldoInicial],
          ...res.r.linhas.map((l) => [dataBr(l.data), l.numero, l.historico, l.documento, l.contrapartida, l.entrada || null, l.saida || null, l.saldo]),
          ['', '', 'Totais', '', '', res.r.totalEntradas, res.r.totalSaidas, res.r.saldoFinal],
        ]));
        break;
      case 'balancete':
        baixarArquivo(nome, csv(['Código', 'Conta', 'Natureza', 'Saldo anterior', 'Débitos', 'Créditos', 'Saldo atual'],
          res.r.linhas.map((l) => [l.codigo, l.nome, l.natureza, l.saldoAnterior, l.debitos, l.creditos, l.saldoAtual])));
        break;
      case 'balanco': {
        const linhas = (titulo: string, ls: LinhaDoBalanco[]) => [[titulo, '', null] as (string | number | null)[], ...ls.map((l) => [l.codigo, l.nome, l.valor])];
        baixarArquivo(nome, csv(['Código', 'Conta', 'Valor'], [
          ...linhas('ATIVO', res.r.ativo), ['', 'Total do ativo', res.r.totalAtivo],
          ...linhas('PASSIVO', res.r.passivo), ['', 'Total do passivo', res.r.totalPassivo],
          ...linhas('PATRIMÔNIO LÍQUIDO', res.r.patrimonioLiquido), ['', 'Resultado do período', res.r.resultadoDoPeriodo],
          ['', 'Total do patrimônio líquido', res.r.totalPatrimonioLiquido],
        ]));
        break;
      }
      case 'dre':
        baixarArquivo(nome, csv(['Linha', 'Conta', 'Valor'], [
          ...res.r.secoes.flatMap((s) => [[s.rotulo, '', s.total] as (string | number)[], ...s.contas.map((c) => ['', `${c.codigo} ${c.nome}`, c.valor])]),
          ['Resultado líquido do período', '', res.r.resultadoLiquido],
        ]));
        break;
      case 'fluxo-de-caixa':
        baixarArquivo(nome, csv(['Atividade', 'Conta', 'Valor'], [
          ['Saldo inicial', '', res.r.saldoInicial],
          ...res.r.atividades.flatMap((a) => [
            ...a.entradas.map((i) => [a.rotulo, `${i.codigo} ${i.nome}`, i.valor]),
            ...a.saidas.map((i) => [a.rotulo, `${i.codigo} ${i.nome}`, -i.valor]),
            [a.rotulo, 'Líquido', a.liquido],
          ]),
          ['Saldo final', '', res.r.saldoFinal],
        ]));
        break;
    }
  }
}
