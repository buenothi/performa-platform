import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Conta, FinanceiroApi, GrupoContabil, formatarMoeda } from '@performa/shared';

/**
 * Ativo ou Passivo (com o Patrimônio Líquido): as contas do grupo com o saldo de hoje. Cada conta abre o razão; bens,
 * empréstimos e capital entram por Lançamentos (ou pelas despesas, no caso de uma compra).
 */
@Component({
  selector: 'app-contas-do-grupo',
  imports: [MatButtonModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="barra">
      <p class="dica">{{ explicacao() }}</p>
      <a mat-stroked-button routerLink="/financeiro/lancamentos">Novo lançamento</a>
    </div>
    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar as contas.</p> }
      @default {
        <div class="cartao tabela">
          <table>
            <caption class="sr">Contas e saldos</caption>
            <thead><tr><th scope="col">Conta</th><th scope="col" class="valor">Saldo hoje</th></tr></thead>
            <tbody>
              @for (c of contas(); track c.id) {
                <tr [class.sintetica]="c.tipo === 'SINTETICA'" [class.inativa]="!c.ativa">
                  <td [style.padding-left.px]="8 + (c.nivel - 1) * 20">
                    <a [routerLink]="['/financeiro/relatorios']" [queryParams]="{ tipo: 'razao', conta: c.id }">{{ c.codigo }} {{ c.nome }}</a>
                    @if (c.disponibilidade && c.tipo === 'ANALITICA') { <span class="badge">caixa e bancos</span> }
                    @if (!c.ativa) { <span class="badge">desativada</span> }
                  </td>
                  <td class="valor" [class.negativo]="(c.saldo ?? 0) < 0">{{ moeda(c.saldo) }}</td>
                </tr>
              }
            </tbody>
            <tfoot><tr><th scope="row">Total</th><td class="valor">{{ moeda(total()) }}</td></tr></tfoot>
          </table>
        </div>
      }
    }
  `,
  styles: `
    .barra { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; margin-bottom: 12px; }
    .dica { margin: 0; color: var(--ink-2); max-width: 80ch; }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; }
    th, td { padding: 8px; border-bottom: 1px solid var(--line); text-align: left; }
    a { color: var(--ink); text-decoration: none; }
    a:hover { text-decoration: underline; }
    .sintetica { font-weight: 600; background: var(--bg-alt); }
    .inativa { color: var(--ink-2); }
    .badge { margin-left: 8px; font-weight: 400; }
    .valor { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
    .negativo { color: var(--perigo); }
    tfoot th, tfoot td { font-weight: 700; border-bottom: 0; }
  `,
})
export class ContasDoGrupo {
  private readonly api = inject(FinanceiroApi);
  private readonly grupos = inject(ActivatedRoute).snapshot.data['grupos'] as GrupoContabil[];
  protected readonly contas = signal<Conta[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly moeda = formatarMoeda;
  /** Soma das contas de primeiro nível abaixo do grupo (2.1, 2.2 e 2.3 no passivo; 1 no ativo). */
  protected readonly total = computed(() => {
    const raiz = this.grupos.includes('ATIVO') ? '1' : '2';
    return this.contas().filter((c) => c.codigo === raiz).reduce((s, c) => s + (c.saldo ?? 0), 0);
  });
  protected readonly explicacao = computed(() =>
    this.grupos.includes('ATIVO')
      ? 'Bens e direitos da Performa: caixa e bancos, clientes a receber, equipamentos. Clique numa conta para ver o razão.'
      : 'Obrigações (fornecedores, tributos, empréstimos) e o patrimônio líquido (capital e lucros). Clique numa conta para ver o razão.',
  );

  constructor() {
    this.api.contas(true).subscribe({
      next: (l) => {
        this.contas.set(l.filter((c) => this.grupos.includes(c.grupo) || (c.codigo === '2' && this.grupos.includes('PASSIVO'))));
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
