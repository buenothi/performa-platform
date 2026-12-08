import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ContratoResumo, MeusContratosApi, STATUS_CONTRATO, classeDoStatus, formatarMoeda, Icone } from '@performa/shared';

/** Contratos da própria empresa, em cartões (mobile-first). */
@Component({
  selector: 'app-meus-contratos',
  imports: [Icone, DatePipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1><pf-icone nome="contratos" />Contratos</h1>
    @if (erro()) {
      <p class="alerta" role="alert">Não foi possível carregar seus contratos. Tente de novo em instantes.</p>
    } @else if (contratos(); as lista) {
      @if (lista.length) {
        <ul class="cartoes">
          @for (c of lista; track c.id) {
            <li class="cartao" [class.proxima]="c.status === 'AGUARDANDO_ASSINATURA'">
              <div class="linha">
                <h2><a [routerLink]="['/contratos', c.id]">Contrato {{ c.numero }}</a></h2>
                <span [class]="'badge ' + classe(c.status)">{{ status[c.status] }}</span>
              </div>
              <p>{{ moeda(c.valorMensalTotal) }} por mês
                @if (c.vigenciaInicio) { · início em {{ c.vigenciaInicio | date: 'dd/MM/yyyy' }} }
              </p>
              @if (c.status === 'AGUARDANDO_ASSINATURA') {
                <p class="etiqueta">Aguardando seu aceite</p>
              }
            </li>
          }
        </ul>
      } @else {
        <p class="vazio">Nenhum contrato por aqui ainda. Quando a Performa enviar o seu, ele aparece nesta página.</p>
      }
    } @else {
      <div class="esqueleto" aria-busy="true" aria-label="Carregando contratos"></div>
    }
  `,
  styles: `
    .cartoes { display: grid; gap: 12px; margin: 0; padding: 0; list-style: none; }
    .cartao { padding: 16px; }
    .proxima { border-color: var(--brand-dark); }
    .linha { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; justify-content: space-between; }
    h2 { margin: 0; font-size: 1.05rem; }
    h2 a { display: inline-block; min-height: 44px; line-height: 44px; }
    .cartao p { margin: 4px 0 0; color: var(--ink-2); }
    .etiqueta { font-size: .8125rem; font-weight: 700; color: var(--brand-dark) !important; text-transform: uppercase; letter-spacing: .04em; }
  `,
})
export class MeusContratos {
  protected readonly contratos = signal<ContratoResumo[] | null>(null);
  protected readonly erro = signal(false);
  protected readonly status = STATUS_CONTRATO;
  protected readonly classe = classeDoStatus;
  protected readonly moeda = formatarMoeda;

  constructor() {
    inject(MeusContratosApi).listar().subscribe({
      next: (l) => this.contratos.set(l),
      error: () => this.erro.set(true),
    });
  }
}
