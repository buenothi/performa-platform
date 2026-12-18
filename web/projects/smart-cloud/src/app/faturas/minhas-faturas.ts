import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Fatura, Icone, MinhasFaturasApi, competencia, dataBr, formatarMoeda } from '@performa/shared';

/** Faturas da própria empresa, em cartões (mobile-first): pagar as em aberto e baixar a nota fiscal das pagas. */
@Component({
  selector: 'app-minhas-faturas',
  imports: [Icone],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1><pf-icone nome="financeiro" />Faturas</h1>
    @if (semAcesso()) {
      <p class="vazio">As faturas ficam com quem cuida do financeiro da sua empresa. Peça ao administrador da conta.</p>
    } @else if (erro()) {
      <p class="alerta" role="alert">Não foi possível carregar suas faturas. Tente de novo em instantes.</p>
    } @else if (faturas(); as lista) {
      @if (lista.length) {
        <ul class="cartoes">
          @for (f of lista; track f.id) {
            <li class="cartao" [class.atrasada]="f.status === 'VENCIDA'">
              <div class="linha">
                <h2>{{ f.descricao }}</h2>
                <span [class]="'badge ' + classe(f)">{{ rotulo(f) }}</span>
              </div>
              <p>
                {{ moeda(f.status === 'RECEBIDA' ? f.valor : f.saldo) }}
                · {{ f.status === 'RECEBIDA' ? 'paga em ' + data(f.pagaEm) : 'vence em ' + data(f.vencimento) }}
                · competência {{ comp(f.competencia) }}
              </p>
              <div class="acoes">
                @if (f.linkPagamento) {
                  <a class="botao" [href]="f.linkPagamento" target="_blank" rel="noopener">Pagar (boleto, Pix ou cartão)</a>
                }
                @if (f.nota; as n) {
                  @if (n.pdfUrl) {
                    <a class="botao secundario" [href]="n.pdfUrl" target="_blank" rel="noopener">Nota fiscal{{ n.numero ? ' nº ' + n.numero : '' }} (PDF)</a>
                  }
                  @if (n.xmlUrl) { <a class="botao secundario" [href]="n.xmlUrl" target="_blank" rel="noopener">XML</a> }
                }
              </div>
            </li>
          }
        </ul>
      } @else {
        <p class="vazio">Nenhuma fatura por aqui ainda. Quando o contrato começar, as mensalidades aparecem nesta página.</p>
      }
    } @else {
      <div class="esqueleto" aria-busy="true" aria-label="Carregando faturas"></div>
    }
  `,
  styles: `
    .cartoes { display: grid; gap: 12px; margin: 0; padding: 0; list-style: none; }
    .cartao { padding: 16px; }
    .atrasada { border-color: var(--perigo); }
    .linha { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; justify-content: space-between; }
    h2 { margin: 0; font-size: 1.05rem; }
    .cartao p { margin: 4px 0 0; color: var(--ink-2); }
    .acoes { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
    .botao { display: inline-flex; align-items: center; min-height: 44px; padding: 0 16px; border-radius: 8px;
      background: var(--brand-dark); color: #fff; font-weight: 600; text-decoration: none; }
    .botao.secundario { background: transparent; color: var(--brand-dark); border: 1px solid currentColor; }
    .badge.ruim { background: var(--perigo-bg); color: var(--perigo); border-color: transparent; }
  `,
})
export class MinhasFaturas {
  protected readonly faturas = signal<Fatura[] | null>(null);
  protected readonly erro = signal(false);
  protected readonly semAcesso = signal(false);
  protected readonly moeda = formatarMoeda;
  protected readonly data = dataBr;
  protected readonly comp = competencia;

  constructor() {
    inject(MinhasFaturasApi).listar().subscribe({
      next: (l) => this.faturas.set(l),
      error: (e: HttpErrorResponse) => (e.status === 403 ? this.semAcesso.set(true) : this.erro.set(true)),
    });
  }

  protected rotulo(f: Fatura): string {
    if (f.status === 'RECEBIDA') return 'Paga';
    if (f.status === 'VENCIDA') return f.diasDeAtraso > 0 ? `Vencida há ${f.diasDeAtraso} dia(s)` : 'Vencida';
    return 'Em aberto';
  }

  protected classe(f: Fatura): string {
    return f.status === 'RECEBIDA' ? 'ok' : f.status === 'VENCIDA' ? 'ruim' : '';
  }
}
