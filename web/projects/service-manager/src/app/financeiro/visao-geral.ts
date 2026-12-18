import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import {
  FinanceiroApi,
  ResumoFinanceiro,
  Sessao,
  SituacaoDoCliente,
  dataBr,
  formatarMoeda,
  mensagemDeErro,
} from '@performa/shared';

/** Números do mês e o controle diário de adimplentes e inadimplentes. */
@Component({
  selector: 'app-financeiro-visao-geral',
  imports: [MatButtonModule, MatTableModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="barra">
      <p class="dica">A rotina roda todo dia às 6h: fatura os contratos ativos, envia ao banco, traz os pagamentos e marca quem venceu.</p>
      @if (sessao.pode('financeiro:editar')) {
        <button mat-flat-button type="button" (click)="rodar()" [disabled]="rodando()">
          {{ rodando() ? 'Rodando…' : 'Rodar agora' }}
        </button>
      }
    </div>

    @if (resumo(); as r) {
      <section class="numeros" aria-label="Números do mês">
        <div class="cartao numero"><span>Caixa e bancos hoje</span><strong>{{ moeda(r.saldoDisponivel) }}</strong></div>
        <a class="cartao numero" routerLink="/financeiro/receitas"><span>A receber</span><strong>{{ moeda(r.aReceber) }}</strong>
          @if (r.vencido > 0) { <small class="ruim">{{ moeda(r.vencido) }} vencido · {{ r.clientesInadimplentes }} {{ r.clientesInadimplentes === 1 ? 'cliente' : 'clientes' }}</small> }
        </a>
        <a class="cartao numero" routerLink="/financeiro/despesas"><span>A pagar</span><strong>{{ moeda(r.aPagar) }}</strong>
          @if (r.aPagarVencido > 0) { <small class="ruim">{{ moeda(r.aPagarVencido) }} atrasado</small> }
        </a>
        <div class="cartao numero"><span>Receitas do mês</span><strong>{{ moeda(r.receitaDoMes) }}</strong><small>recebido {{ moeda(r.recebidoNoMes) }}</small></div>
        <div class="cartao numero"><span>Custos e despesas do mês</span><strong>{{ moeda(r.despesasDoMes) }}</strong><small>pago {{ moeda(r.pagoNoMes) }}</small></div>
        <div class="cartao numero"><span>Resultado do mês</span><strong [class.ruim]="r.resultadoDoMes < 0">{{ moeda(r.resultadoDoMes) }}</strong><small>competência</small></div>
      </section>
    } @else if (estado() === 'carregando') {
      <div class="esqueleto" aria-busy="true" aria-label="Carregando números"></div>
    }

    <h2>Adimplência</h2>
    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando adimplência"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar o financeiro.</p> }
      @default {
        @if (clientes().length === 0) {
          <div class="cartao vazio"><p>Nenhuma cobrança ainda. Elas nascem sozinhas dos contratos ativos.</p></div>
        } @else {
          <p class="contagem">{{ inadimplentes() }} inadimplente(s) e {{ clientes().length - inadimplentes() }} em dia.</p>
          <div class="cartao tabela">
            <table mat-table [dataSource]="clientes()">
              <caption class="sr">Clientes adimplentes e inadimplentes</caption>
              <ng-container matColumnDef="cliente">
                <th mat-header-cell *matHeaderCellDef scope="col">Cliente</th>
                <td mat-cell *matCellDef="let c"><a class="nome" [routerLink]="['/empresas', c.empresaId]">{{ c.razaoSocial ?? 'Empresa' }}</a></td>
              </ng-container>
              <ng-container matColumnDef="situacao">
                <th mat-header-cell *matHeaderCellDef scope="col">Situação</th>
                <td mat-cell *matCellDef="let c">
                  @if (c.inadimplente) { <span class="badge ruim">Inadimplente · {{ c.maiorAtrasoDias }} dia(s)</span> }
                  @else { <span class="badge ok">Em dia</span> }
                </td>
              </ng-container>
              <ng-container matColumnDef="vencido">
                <th mat-header-cell *matHeaderCellDef scope="col" class="valor">Vencido</th>
                <td mat-cell *matCellDef="let c" class="valor">{{ c.vencido > 0 ? moeda(c.vencido) : '—' }}</td>
              </ng-container>
              <ng-container matColumnDef="aberto">
                <th mat-header-cell *matHeaderCellDef scope="col" class="valor">Em aberto</th>
                <td mat-cell *matCellDef="let c" class="valor">{{ moeda(c.emAberto) }}</td>
              </ng-container>
              <ng-container matColumnDef="proximo">
                <th mat-header-cell *matHeaderCellDef scope="col">Próximo vencimento</th>
                <td mat-cell *matCellDef="let c">{{ data(c.proximoVencimento) }}</td>
              </ng-container>
              <ng-container matColumnDef="recebido">
                <th mat-header-cell *matHeaderCellDef scope="col" class="valor">Recebido em 12 meses</th>
                <td mat-cell *matCellDef="let c" class="valor">{{ moeda(c.recebido12Meses) }}</td>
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
    .barra { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; margin-bottom: 16px; }
    .dica { margin: 0; color: var(--ink-2); max-width: 70ch; }
    .numeros { display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 12px; margin-bottom: 24px; }
    .numero { display: flex; flex-direction: column; gap: 4px; padding: 16px; color: var(--ink); text-decoration: none; }
    a.numero:hover { border-color: var(--brand-dark); }
    .numero span { color: var(--ink-2); font-size: .875rem; }
    .numero strong { font-size: 1.375rem; font-variant-numeric: tabular-nums; }
    .numero small { color: var(--ink-2); }
    .ruim { color: var(--perigo) !important; }
    .badge.ruim { background: var(--perigo-bg); border-color: transparent; }
    h2 { font-size: 1.125rem; margin: 8px 0 8px; }
    .contagem { color: var(--ink-2); margin: 0 0 8px; }
    .vazio { text-align: center; color: var(--ink-2); }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; }
    .nome { color: var(--ink); font-weight: 600; text-decoration: none; }
    .valor { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
  `,
})
export class VisaoGeralFinanceira {
  private readonly api = inject(FinanceiroApi);
  private readonly snack = inject(MatSnackBar);
  protected readonly sessao = inject(Sessao);
  protected readonly resumo = signal<ResumoFinanceiro | null>(null);
  protected readonly clientes = signal<SituacaoDoCliente[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly rodando = signal(false);
  protected readonly moeda = formatarMoeda;
  protected readonly data = dataBr;
  protected readonly colunas = ['cliente', 'situacao', 'vencido', 'aberto', 'proximo', 'recebido'];
  protected readonly inadimplentes = () => this.clientes().filter((c) => c.inadimplente).length;

  constructor() {
    this.carregar();
  }

  protected rodar(): void {
    this.rodando.set(true);
    this.api.executarRotina().subscribe({
      next: (r) => {
        this.rodando.set(false);
        const partes = [
          `${r.geradas} cobrança(s) gerada(s)`,
          r.bancoConfigurado ? `${r.enviadas} enviada(s) ao banco` : 'banco de cobrança não configurado',
          `${r.recebidas} recebida(s)`,
          `${r.vencidas} vencida(s)`,
        ];
        if (r.errosDeEnvio) partes.push(`${r.errosDeEnvio} com erro de envio`);
        this.snack.open(partes.join(', ') + '.', 'OK', { duration: 8000 });
        this.carregar();
      },
      error: (e) => {
        this.rodando.set(false);
        this.snack.open(mensagemDeErro(e, 'Não foi possível rodar a rotina.'), 'OK');
      },
    });
  }

  private carregar(): void {
    this.api.resumo().subscribe({ next: (r) => this.resumo.set(r), error: () => this.estado.set('erro') });
    this.api.adimplencia().subscribe({
      next: (l) => {
        this.clientes.set(l);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
