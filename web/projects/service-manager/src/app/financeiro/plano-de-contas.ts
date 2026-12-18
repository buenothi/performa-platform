import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import {
  ATIVIDADES,
  AtividadeDoFluxo,
  CLASSES_DRE,
  ClasseDre,
  Conta,
  FinanceiroApi,
  GRUPOS,
  GrupoContabil,
  Natureza,
  PAPEIS_DA_CONTA,
  Sessao,
  TipoDeConta,
  mensagemDeErro,
  opcoes,
} from '@performa/shared';

/** Grupo de cada papel da automação: só contas analíticas desse grupo podem assumir o papel. */
const GRUPO_DO_PAPEL: Record<string, GrupoContabil> = {
  CAIXA: 'ATIVO',
  BANCO_PADRAO: 'ATIVO',
  BANCO_COBRANCA: 'ATIVO',
  CLIENTES: 'ATIVO',
  FORNECEDORES: 'PASSIVO',
  LUCROS_ACUMULADOS: 'PATRIMONIO_LIQUIDO',
  RECEITA_MENSALIDADE: 'RECEITA',
  RECEITA_IMPLANTACAO: 'RECEITA',
  RECEITA_AVULSA: 'RECEITA',
  DESCONTOS: 'RECEITA',
  JUROS_RECEBIDOS: 'RECEITA',
  TARIFAS: 'DESPESA',
};

/** Próximo código livre sob a conta-mãe: 1.1.1 → 1.1.1.04 se já existem 01 a 03. */
export function proximoCodigo(pai: Conta, contas: Conta[]): string {
  const filhos = contas.filter((c) => c.contaPaiId === pai.id).map((c) => c.codigo.split('.').pop()!);
  const largura = filhos.length ? Math.max(...filhos.map((f) => f.length)) : pai.nivel + 1 >= 4 ? 2 : 1;
  const proximo = filhos.length ? Math.max(...filhos.map(Number)) + 1 : 1;
  return `${pai.codigo}.${String(proximo).padStart(largura, '0')}`;
}

interface DadosDoDialogo {
  contas: Conta[];
  /** Conta em edição; sem ela é uma conta nova sob `pai`. */
  conta?: Conta;
  pai?: Conta;
}

/** Cria ou edita uma conta. Código, tipo, natureza e conta-mãe só se escolhem na criação. */
@Component({
  selector: 'app-dialogo-conta',
  imports: [ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>{{ d.conta ? 'Editar conta ' + d.conta.codigo : 'Nova conta' }}</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
        @if (!d.conta) {
          <mat-form-field class="campo">
            <mat-label>Dentro de</mat-label>
            <mat-select formControlName="contaPaiId" required (selectionChange)="sugerirCodigo()">
              @for (c of sinteticas; track c.id) {
                <mat-option [value]="c.id">{{ c.codigo }} - {{ c.nome }}</mat-option>
              }
            </mat-select>
            <mat-hint>Só contas sintéticas (de agrupamento) recebem subcontas.</mat-hint>
          </mat-form-field>
          <div class="linha">
            <mat-form-field>
              <mat-label>Código</mat-label>
              <input matInput formControlName="codigo" required maxlength="40" />
              <mat-hint>Código da mãe + "." + número</mat-hint>
            </mat-form-field>
            <mat-form-field>
              <mat-label>Tipo</mat-label>
              <mat-select formControlName="tipo">
                <mat-option value="ANALITICA">Analítica (recebe lançamentos)</mat-option>
                <mat-option value="SINTETICA">Sintética (agrupa outras contas)</mat-option>
              </mat-select>
            </mat-form-field>
            <mat-form-field>
              <mat-label>Natureza</mat-label>
              <mat-select formControlName="natureza">
                <mat-option [value]="null">A da conta-mãe</mat-option>
                <mat-option value="DEVEDORA">Devedora</mat-option>
                <mat-option value="CREDORA">Credora (retificadora no ativo)</mat-option>
              </mat-select>
            </mat-form-field>
          </div>
        }
        <mat-form-field class="campo">
          <mat-label>Nome</mat-label>
          <input matInput formControlName="nome" required maxlength="150" cdkFocusInitial />
          <mat-error>Dê um nome à conta.</mat-error>
        </mat-form-field>
        @if (grupo() === 'ATIVO') {
          <mat-checkbox formControlName="disponibilidade">É caixa ou banco (entra no livro-caixa)</mat-checkbox>
        }
        <div class="linha">
          @if (grupo() === 'RECEITA' || grupo() === 'DESPESA') {
            <mat-form-field>
              <mat-label>Linha da DRE</mat-label>
              <mat-select formControlName="classeDre">
                <mat-option [value]="null">A da conta-mãe{{ herdada() ? ' (' + herdada() + ')' : '' }}</mat-option>
                @for (o of classes; track o[0]) { <mat-option [value]="o[0]">{{ o[1] }}</mat-option> }
              </mat-select>
            </mat-form-field>
          }
          <mat-form-field>
            <mat-label>Atividade no fluxo de caixa</mat-label>
            <mat-select formControlName="atividadeFluxo">
              <mat-option [value]="null">A da conta-mãe</mat-option>
              @for (o of atividades; track o[0]) { <mat-option [value]="o[0]">{{ o[1] }}</mat-option> }
            </mat-select>
          </mat-form-field>
        </div>
        <mat-form-field class="campo">
          <mat-label>Descrição</mat-label>
          <textarea matInput formControlName="descricao" rows="2" maxlength="500"></textarea>
        </mat-form-field>
        @if (d.conta) {
          <mat-checkbox formControlName="ativa">Conta ativa</mat-checkbox>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="enviando()">{{ enviando() ? 'Salvando…' : 'Salvar' }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .campo { width: 100%; margin-top: 16px; }
    .linha { display: flex; gap: 16px 12px; flex-wrap: wrap; margin-top: 16px; }
    .linha mat-form-field { flex: 1 1 160px; }
  `,
})
export class DialogoConta {
  protected readonly d = inject<DadosDoDialogo>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoConta, Conta>>(MatDialogRef);
  private readonly api = inject(FinanceiroApi);
  protected readonly sinteticas = this.d.contas.filter((c) => c.tipo === 'SINTETICA' && c.ativa);
  protected readonly classes = opcoes(CLASSES_DRE);
  protected readonly atividades = opcoes(ATIVIDADES);
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    contaPaiId: [this.d.pai?.id ?? '', this.d.conta ? [] : [Validators.required]],
    codigo: [this.d.pai ? proximoCodigo(this.d.pai, this.d.contas) : '', this.d.conta ? [] : [Validators.required]],
    tipo: ['ANALITICA' as TipoDeConta],
    natureza: [null as Natureza | null],
    nome: [this.d.conta?.nome ?? '', Validators.required],
    disponibilidade: [this.d.conta?.disponibilidade ?? this.d.pai?.disponibilidade ?? false],
    classeDre: [(this.d.conta?.classeDre ?? null) as ClasseDre | null],
    atividadeFluxo: [(this.d.conta?.atividadeFluxo ?? null) as AtividadeDoFluxo | null],
    descricao: [this.d.conta?.descricao ?? ''],
    ativa: [this.d.conta?.ativa ?? true],
  });
  private readonly paiId = signal(this.form.controls.contaPaiId.value);
  private readonly pai = computed(() => this.d.contas.find((c) => c.id === this.paiId()));
  protected readonly grupo = computed<GrupoContabil | undefined>(() => this.d.conta?.grupo ?? this.pai()?.grupo);
  /** Linha da DRE que a conta recebe se não escolher uma. */
  protected readonly herdada = computed(() => {
    const ref = this.d.conta ? this.d.contas.find((c) => c.id === this.d.conta!.contaPaiId) : this.pai();
    const classe = ref?.classeDreEfetiva;
    return classe ? CLASSES_DRE[classe] : null;
  });

  protected sugerirCodigo(): void {
    this.paiId.set(this.form.controls.contaPaiId.value);
    const pai = this.pai();
    if (pai) this.form.controls.codigo.setValue(proximoCodigo(pai, this.d.contas));
  }

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const comum = {
      nome: v.nome.trim(),
      disponibilidade: this.grupo() === 'ATIVO' && v.disponibilidade,
      classeDre: this.grupo() === 'RECEITA' || this.grupo() === 'DESPESA' ? v.classeDre : null,
      atividadeFluxo: v.atividadeFluxo,
      descricao: v.descricao.trim() || null,
    };
    const pedido = this.d.conta
      ? this.api.atualizarConta(this.d.conta, { ...comum, ativa: v.ativa })
      : this.api.criarConta({ ...comum, contaPaiId: v.contaPaiId, codigo: v.codigo.trim(), tipo: v.tipo, natureza: v.natureza });
    this.enviando.set(true);
    pedido.subscribe({
      next: (c) => this.ref.close(c),
      error: (e) => {
        this.enviando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível salvar a conta.'));
      },
    });
  }
}

/**
 * Plano de contas: a árvore com os cinco grupos (1 Ativo, 2 Passivo e PL, 3 Receitas, 4 Custos e despesas). Quem tem
 * financeiro:configurar cria, edita, desativa e exclui contas (as que nunca foram usadas) e escolhe as contas da automação.
 */
@Component({
  selector: 'app-plano-de-contas',
  imports: [MatButtonModule, MatFormFieldModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="barra">
      <p class="dica">
        Crie as contas livremente dentro dos grupos. As analíticas recebem lançamentos; as sintéticas somam as de baixo.
        Uma conta já usada não se exclui: desative.
      </p>
      @if (podeEditar) { <button mat-flat-button type="button" (click)="nova()">Nova conta</button> }
    </div>
    @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar o plano de contas.</p> }
      @default {
        <label class="filtro">
          <input type="checkbox" [checked]="mostrarInativas()" (change)="mostrarInativas.set(!mostrarInativas())" />
          Mostrar contas desativadas
        </label>
        <div class="cartao tabela">
          <table>
            <caption class="sr">Plano de contas</caption>
            <thead>
              <tr>
                <th scope="col">Conta</th>
                <th scope="col">Tipo</th>
                <th scope="col">Natureza</th>
                <th scope="col">DRE / fluxo</th>
                @if (podeEditar) { <th scope="col"><span class="sr">Ações</span></th> }
              </tr>
            </thead>
            <tbody>
              @for (c of visiveis(); track c.id) {
                <tr [class.sintetica]="c.tipo === 'SINTETICA'" [class.inativa]="!c.ativa">
                  <td [style.padding-left.px]="8 + (c.nivel - 1) * 20">
                    {{ c.codigo }} {{ c.nome }}
                    @if (c.nivel === 1) { <span class="badge">{{ grupos[c.grupo] }}</span> }
                    @if (c.papel) { <span class="badge ok" [title]="papeis[c.papel]">automação</span> }
                    @if (c.disponibilidade && c.tipo === 'ANALITICA') { <span class="badge">caixa e bancos</span> }
                    @if (!c.ativa) { <span class="badge">desativada</span> }
                  </td>
                  <td>{{ c.tipo === 'SINTETICA' ? 'Sintética' : 'Analítica' }}</td>
                  <td>{{ c.natureza === 'DEVEDORA' ? 'Devedora' : 'Credora' }}</td>
                  <td class="fraco">
                    {{ c.classeDreEfetiva ? classesDre[c.classeDreEfetiva] : '' }}
                    {{ c.classeDreEfetiva ? '·' : '' }} {{ atividades[c.atividadeFluxoEfetiva] }}
                  </td>
                  @if (podeEditar) {
                    <td class="acoes">
                      @if (c.tipo === 'SINTETICA' && c.ativa) {
                        <button mat-button type="button" (click)="nova(c)" [attr.aria-label]="'Nova conta em ' + c.nome">+ Subconta</button>
                      }
                      @if (c.nivel > 1) {
                        <button mat-button type="button" (click)="editar(c)" [attr.aria-label]="'Editar ' + c.nome">Editar</button>
                        @if (!c.papel && !maes().has(c.id)) {
                          <button mat-button type="button" class="perigo" (click)="excluir(c)" [attr.aria-label]="'Excluir ' + c.nome">Excluir</button>
                        }
                      }
                    </td>
                  }
                </tr>
              }
            </tbody>
          </table>
        </div>

        <section class="cartao automacao" aria-labelledby="titulo-automacao">
          <h2 id="titulo-automacao">Contas da automação</h2>
          <p class="dica">
            O faturamento, os recebimentos e as despesas lançam nestas contas. Troque se criar uma conta mais específica
            (outro banco de cobrança, por exemplo).
          </p>
          <div class="papeis">
            @for (p of papeisLista; track p[0]) {
              <mat-form-field>
                <mat-label>{{ p[1] }}</mat-label>
                <mat-select [value]="contaDoPapel()[p[0]]" [disabled]="!podeEditar" (selectionChange)="definirPapel(p[0], $event.value)">
                  @for (c of candidatas(p[0]); track c.id) { <mat-option [value]="c.id">{{ c.codigo }} - {{ c.nome }}</mat-option> }
                </mat-select>
              </mat-form-field>
            }
          </div>
        </section>
      }
    }
  `,
  styles: `
    .barra { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; margin-bottom: 12px; }
    .dica { margin: 0; color: var(--ink-2); max-width: 80ch; }
    .filtro { display: inline-flex; gap: 6px; align-items: center; margin-bottom: 8px; color: var(--ink-2); }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; }
    th, td { padding: 6px 8px; border-bottom: 1px solid var(--line); text-align: left; vertical-align: middle; }
    .sintetica { font-weight: 600; background: var(--bg-alt); }
    .inativa { color: var(--ink-2); }
    .badge { margin-left: 8px; font-weight: 400; }
    .fraco { color: var(--ink-2); font-weight: 400; }
    .acoes { white-space: nowrap; text-align: right; font-weight: 400; }
    .perigo { color: var(--perigo); }
    .automacao { margin-top: 24px; }
    .automacao h2 { margin: 0 0 4px; font-size: 1.1rem; }
    .papeis { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 8px 16px; margin-top: 12px; }
  `,
})
export class PlanoDeContas {
  private readonly api = inject(FinanceiroApi);
  private readonly dialogo = inject(MatDialog);
  private readonly aviso = inject(MatSnackBar);
  protected readonly podeEditar = inject(Sessao).pode('financeiro:configurar');
  protected readonly contas = signal<Conta[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly erro = signal<string | null>(null);
  protected readonly mostrarInativas = signal(false);
  protected readonly grupos = GRUPOS;
  protected readonly papeis = PAPEIS_DA_CONTA;
  protected readonly papeisLista = opcoes(PAPEIS_DA_CONTA);
  protected readonly classesDre = CLASSES_DRE;
  protected readonly atividades = ATIVIDADES;
  protected readonly visiveis = computed(() => this.contas().filter((c) => c.ativa || this.mostrarInativas()));
  /** Contas com subcontas: não se excluem (primeiro as de baixo). */
  protected readonly maes = computed(() => new Set(this.contas().map((c) => c.contaPaiId).filter((id): id is string => !!id)));
  protected readonly contaDoPapel = computed(() =>
    Object.fromEntries(this.contas().filter((c) => c.papel).map((c) => [c.papel!, c.id])),
  );

  constructor() {
    this.carregar();
  }

  protected candidatas(papel: string): Conta[] {
    const grupo = GRUPO_DO_PAPEL[papel];
    return this.contas().filter((c) => c.tipo === 'ANALITICA' && c.ativa && (!grupo || c.grupo === grupo));
  }

  protected nova(pai?: Conta): void {
    this.dialogo
      .open(DialogoConta, { data: { contas: this.contas(), pai } satisfies DadosDoDialogo, width: '640px' })
      .afterClosed()
      .subscribe((c) => {
        if (!c) return;
        this.aviso.open(`Conta ${c.codigo} criada.`, 'OK', { duration: 4000 });
        this.carregar();
      });
  }

  protected editar(conta: Conta): void {
    this.dialogo
      .open(DialogoConta, { data: { contas: this.contas(), conta } satisfies DadosDoDialogo, width: '640px' })
      .afterClosed()
      .subscribe((c) => c && this.carregar());
  }

  protected excluir(conta: Conta): void {
    this.erro.set(null);
    this.api.excluirConta(conta.id).subscribe({
      next: () => {
        this.aviso.open(`Conta ${conta.codigo} excluída.`, 'OK', { duration: 4000 });
        this.carregar();
      },
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível excluir a conta.')),
    });
  }

  protected definirPapel(papel: string, contaId: string): void {
    this.erro.set(null);
    this.api.definirPapel(papel, contaId).subscribe({
      next: () => {
        this.aviso.open(`${PAPEIS_DA_CONTA[papel]}: conta trocada.`, 'OK', { duration: 4000 });
        this.carregar();
      },
      error: (e) => {
        this.erro.set(mensagemDeErro(e, 'Não foi possível trocar a conta.'));
        this.carregar();
      },
    });
  }

  private carregar(): void {
    this.api.contas().subscribe({
      next: (l) => {
        this.contas.set(l);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
