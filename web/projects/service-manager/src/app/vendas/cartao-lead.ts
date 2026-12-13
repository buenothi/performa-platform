import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatMenuModule } from '@angular/material/menu';
import { RouterLink } from '@angular/router';
import {
  CANAIS,
  ESTAGIOS_DO_LEAD,
  EstagioDoLead,
  FUNIL,
  Lead,
  diasDesde,
  formatarMoeda,
  prazo,
} from '@performa/shared';

/** Cartão do lead no quadro do funil. O menu "Mover para" é a alternativa ao arrastar (teclado e celular). */
@Component({
  selector: 'app-cartao-lead',
  imports: [DatePipe, RouterLink, MatButtonModule, MatMenuModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="topo">
      <a class="nome" draggable="false" [routerLink]="['/vendas/leads', lead().id]">{{ lead().nome }}</a>
      @if (podeEditar()) {
        <button
          mat-icon-button
          type="button"
          class="mais"
          [matMenuTriggerFor]="menu"
          [attr.aria-label]="'Mover ' + lead().nome + ' para outro estágio'"
        >
          <svg viewBox="0 -960 960 960" aria-hidden="true">
            <path
              fill="currentColor"
              d="M480-160q-33 0-56.5-23.5T400-240q0-33 23.5-56.5T480-320q33 0 56.5 23.5T560-240q0 33-23.5 56.5T480-160Zm0-240q-33 0-56.5-23.5T400-480q0-33 23.5-56.5T480-560q33 0 56.5 23.5T560-480q0 33-23.5 56.5T480-400Zm0-240q-33 0-56.5-23.5T400-720q0-33 23.5-56.5T480-800q33 0 56.5 23.5T560-720q0 33-23.5 56.5T480-640Z"
            />
          </svg>
        </button>
        <mat-menu #menu="matMenu">
          <span class="titulo-menu" aria-hidden="true">Mover para</span>
          @for (e of estagios; track e) {
            @if (e !== lead().estagio) {
              <button mat-menu-item type="button" (click)="mover.emit(e)">{{ rotulos[e] }}</button>
            }
          }
        </mat-menu>
      }
    </div>
    @if (lead().empresa) {
      <p class="empresa">{{ lead().empresa }}</p>
    }
    <div class="selos">
      <span class="badge">{{ canais[lead().canal] }}</span>
      @if (lead().valorEstimado != null) {
        <span class="valor">{{ moeda(lead().valorEstimado) }}/mês</span>
      }
    </div>
    @if (lead().estagio === 'PERDIDO' && lead().motivoPerda) {
      <p class="motivo">{{ lead().motivoPerda }}</p>
    } @else if (lead().empresaId) {
      <p class="ok-texto">Virou cliente</p>
    } @else if (lead().proximaTarefaEm; as proxima) {
      <p class="tarefa" [class.atrasada]="situacao() === 'ATRASADA'">
        @switch (situacao()) {
          @case ('ATRASADA') {
            <span class="badge alerta">Atrasada</span>
          }
          @case ('HOJE') {
            <span class="badge alerta-leve">Hoje</span>
          }
        }
        Próxima tarefa {{ proxima | date: 'dd/MM HH:mm' }}
      </p>
    } @else if (aberto()) {
      <p class="sem-tarefa">Sem próxima tarefa</p>
    }
    <p class="rodape">
      <span>{{ lead().responsavel?.nome ?? 'Sem responsável' }}</span>
      <span>{{ dias() === 0 ? 'hoje' : 'há ' + dias() + (dias() === 1 ? ' dia' : ' dias') }}</span>
    </p>
  `,
  styles: `
    :host {
      display: block;
      background: #fff;
      border: 1px solid var(--line);
      border-radius: 10px;
      padding: 10px 12px;
    }
    .topo {
      display: flex;
      align-items: flex-start;
      justify-content: space-between;
      gap: 4px;
    }
    .nome {
      color: var(--ink);
      font-weight: 600;
      text-decoration: none;
      overflow-wrap: anywhere;
      padding-top: 4px;
    }
    .nome:hover {
      color: var(--brand-dark);
      text-decoration: underline;
    }
    .mais {
      --mat-icon-button-state-layer-size: 32px;
      width: 32px;
      height: 32px;
      padding: 4px;
      margin: -4px -6px 0 0;
      flex: none;
    }
    .mais svg {
      width: 20px;
      height: 20px;
    }
    .titulo-menu {
      display: block;
      padding: 8px 16px 4px;
      font-size: 0.75rem;
      color: var(--ink-2);
      text-transform: uppercase;
      letter-spacing: 0.04em;
    }
    p {
      margin: 4px 0 0;
      font-size: 0.8125rem;
    }
    .empresa {
      color: var(--ink-2);
    }
    .selos {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
      align-items: center;
      margin-top: 8px;
    }
    .badge {
      font-size: 0.75rem;
      padding: 0 8px;
    }
    .badge.alerta {
      background: var(--perigo-bg);
      color: var(--perigo);
      border-color: transparent;
    }
    .valor {
      font-size: 0.8125rem;
      font-weight: 600;
      font-variant-numeric: tabular-nums;
    }
    .tarefa {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
      align-items: center;
      color: var(--ink-2);
    }
    .tarefa.atrasada {
      color: var(--perigo);
    }
    .sem-tarefa {
      color: var(--atencao);
    }
    .motivo {
      color: var(--ink-2);
      font-style: italic;
    }
    .ok-texto {
      color: var(--ok);
      font-weight: 600;
    }
    .rodape {
      display: flex;
      justify-content: space-between;
      gap: 8px;
      color: var(--ink-2);
      margin-top: 8px;
      font-size: 0.75rem;
    }
  `,
})
export class CartaoLead {
  readonly lead = input.required<Lead>();
  readonly podeEditar = input(false);
  readonly mover = output<EstagioDoLead>();
  protected readonly canais = CANAIS;
  protected readonly rotulos = ESTAGIOS_DO_LEAD;
  protected readonly estagios = FUNIL;
  protected readonly moeda = formatarMoeda;
  protected readonly dias = computed(() => diasDesde(this.lead().estagioDesde));
  protected readonly aberto = computed(() => !['GANHO', 'PERDIDO'].includes(this.lead().estagio));
  protected readonly situacao = computed(() => {
    const p = this.lead().proximaTarefaEm;
    return p ? prazo(p) : null;
  });
}
