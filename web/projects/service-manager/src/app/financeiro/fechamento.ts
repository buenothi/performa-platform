import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import {
  Exercicio,
  Fechamento as DadosDoFechamento,
  FinanceiroApi,
  PedirMotivo,
  Sessao,
  dataBr,
  formatarMoeda,
  mensagemDeErro,
} from '@performa/shared';

/**
 * Fechamento: encerramento do exercício (apuração do resultado em 31/12 contra lucros ou prejuízos acumulados, Lei
 * 6.404 art. 189 a 191) e o fechamento do período, que impede lançamentos com data até a data escolhida.
 */
@Component({
  selector: 'app-fechamento',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando o fechamento"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar o fechamento.</p> }
      @default {
        @if (dados(); as d) {
          <section class="cartao" aria-labelledby="t-periodo">
            <h2 id="t-periodo">Período fechado</h2>
            <p class="dica">
              @if (d.bloqueadoAte) {
                Nenhum lançamento entra com data até <strong>{{ data(d.bloqueadoAte) }}</strong>. O que a automação gerar
                para antes disso (um pagamento avisado com atraso, por exemplo) entra no primeiro dia aberto.
              } @else {
                Todo o livro está aberto para lançamentos.
              }
            </p>
            @if (podeConfigurar) {
              <div class="linha">
                <mat-form-field>
                  <mat-label>Fechar até</mat-label>
                  <input matInput type="date" [formControl]="bloqueio" />
                  <mat-hint>Ex.: o último dia do mês já conferido</mat-hint>
                </mat-form-field>
                <button mat-flat-button type="button" (click)="bloquear()" [disabled]="!bloqueio.value">Fechar o período</button>
                @if (d.bloqueadoAte) {
                  <button mat-stroked-button type="button" (click)="abrirTudo()">Abrir o que não está encerrado</button>
                }
              </div>
            }
          </section>

          <section class="cartao" aria-labelledby="t-exercicios">
            <h2 id="t-exercicios">Exercícios</h2>
            <p class="dica">
              Encerrar o exercício zera receitas e despesas contra Lucros ou prejuízos acumulados em 31/12 e fecha o ano.
              A DRE do ano continua mostrando o resultado. Reabrir estorna a apuração; só o último encerrado pode ser reaberto.
            </p>
            <ul class="anos">
              @for (e of d.exercicios; track e.ano) {
                <li>
                  <div class="ano">
                    <strong>{{ e.ano }}</strong>
                    <span [class]="'badge ' + (e.situacao === 'ENCERRADO' ? 'ok' : '')">{{ situacoes[e.situacao] }}</span>
                  </div>
                  <div class="resultado">
                    <span class="sub">{{ e.situacao === 'ENCERRADO' ? 'Resultado apurado' : 'Resultado até agora' }}</span>
                    <span [class.ruim]="e.resultado < 0">{{ e.resultado < 0 ? 'Prejuízo de ' : 'Lucro de ' }}{{ moeda(abs(e.resultado)) }}</span>
                    @if (e.registro?.encerradoEm && e.situacao === 'ENCERRADO') { <span class="sub">Encerrado em {{ dataHora(e.registro!.encerradoEm) }} por {{ e.registro!.encerradoPor }}</span> }
                    @if (e.situacao === 'REABERTO') { <span class="sub">Reaberto: {{ e.registro?.motivoReabertura }}</span> }
                    @if (e.motivoSemEncerrar && e.situacao !== 'ENCERRADO') { <span class="sub">{{ e.motivoSemEncerrar }}</span> }
                  </div>
                  <div class="acoes">
                    <a mat-button [routerLink]="['/financeiro/relatorios']" [queryParams]="{ tipo: 'dre', de: e.ano + '-01-01', ate: e.ano + '-12-31' }">DRE</a>
                    @if (podeConfigurar && e.podeEncerrar) {
                      @if (confirmando() === e.ano) {
                        <button mat-flat-button type="button" (click)="encerrar(e)" [disabled]="enviando()">Confirmar o encerramento de {{ e.ano }}</button>
                        <button mat-button type="button" (click)="confirmando.set(null)">Voltar</button>
                      } @else {
                        <button mat-stroked-button type="button" (click)="confirmando.set(e.ano)">Encerrar {{ e.ano }}</button>
                      }
                    }
                    @if (podeConfigurar && e.podeReabrir) {
                      <button mat-stroked-button type="button" (click)="reabrir(e)">Reabrir</button>
                    }
                  </div>
                </li>
              }
            </ul>
          </section>
        }
      }
    }
  `,
  styles: `
    .cartao { margin-bottom: 16px; }
    h2 { font-size: 1.125rem; margin: 0 0 8px; }
    .dica { color: var(--ink-2); margin: 0 0 12px; }
    .linha { display: flex; flex-wrap: wrap; gap: 12px; align-items: baseline; }
    .anos { list-style: none; margin: 0; padding: 0; }
    .anos li { display: flex; flex-wrap: wrap; gap: 12px 24px; align-items: center; padding: 12px 0; border-top: 1px solid var(--line); }
    .ano { display: flex; gap: 8px; align-items: center; min-width: 160px; }
    .resultado { display: flex; flex-direction: column; flex: 1 1 240px; font-variant-numeric: tabular-nums; }
    .acoes { display: flex; gap: 8px; flex-wrap: wrap; }
    .sub { color: var(--ink-2); font-size: .8125rem; }
    .ruim { color: var(--perigo); }
  `,
})
export class Fechamento {
  private readonly api = inject(FinanceiroApi);
  private readonly snack = inject(MatSnackBar);
  private readonly motivo = inject(PedirMotivo);
  protected readonly podeConfigurar = inject(Sessao).pode('financeiro:configurar');
  protected readonly dados = signal<DadosDoFechamento | null>(null);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly confirmando = signal<number | null>(null);
  protected readonly enviando = signal(false);
  protected readonly bloqueio = new FormControl<string | null>(null);
  protected readonly moeda = formatarMoeda;
  protected readonly data = dataBr;
  protected readonly abs = Math.abs;
  protected readonly situacoes: Record<string, string> = { ABERTO: 'Aberto', ENCERRADO: 'Encerrado', REABERTO: 'Reaberto' };

  constructor() {
    this.carregar();
  }

  protected dataHora(iso: string | null | undefined): string {
    return iso ? new Date(iso).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : '';
  }

  protected bloquear(): void {
    this.salvarBloqueio(this.bloqueio.value, 'Período fechado.');
  }

  protected abrirTudo(): void {
    this.salvarBloqueio(null, 'Período aberto.');
  }

  protected encerrar(e: Exercicio): void {
    this.enviando.set(true);
    this.api.encerrarExercicio(e.ano).subscribe({
      next: () => {
        this.enviando.set(false);
        this.confirmando.set(null);
        this.snack.open(`Exercício de ${e.ano} encerrado.`, 'OK');
        this.carregar();
      },
      error: (err) => {
        this.enviando.set(false);
        this.snack.open(mensagemDeErro(err, 'Não foi possível encerrar o exercício.'), 'OK');
      },
    });
  }

  protected reabrir(e: Exercicio): void {
    this.motivo
      .abrir({
        titulo: `Reabrir o exercício de ${e.ano}`,
        texto: 'A apuração do resultado é estornada e o ano volta a aceitar lançamentos. Depois de corrigir, encerre de novo.',
        rotulo: 'Motivo',
        confirmar: 'Reabrir',
      })
      .subscribe((m) =>
        this.api.reabrirExercicio(e.ano, m).subscribe({
          next: () => this.carregar(),
          error: (err) => this.snack.open(mensagemDeErro(err, 'Não foi possível reabrir.'), 'OK'),
        }),
      );
  }

  private salvarBloqueio(ate: string | null, ok: string): void {
    this.api.bloquearAte(ate).subscribe({
      next: (d) => {
        this.dados.set(d);
        this.bloqueio.setValue(null);
        this.snack.open(ok, 'OK');
      },
      error: (e) => this.snack.open(mensagemDeErro(e, 'Não foi possível mudar o fechamento.'), 'OK'),
    });
  }

  private carregar(): void {
    this.api.fechamento().subscribe({
      next: (d) => {
        this.dados.set(d);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
