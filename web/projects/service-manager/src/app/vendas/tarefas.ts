import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import {
  ESTAGIOS_DO_LEAD,
  Sessao,
  TIPOS_DE_TAREFA,
  Tarefa,
  VendasApi,
  prazo,
} from '@performa/shared';

import { AcoesDeVendas } from './acoes-de-vendas';

export const ICONE_CONCLUIR =
  'M480-80q-85 0-158-30.5T195-195q-54-54-84.5-127T80-480q0-84 30.5-157T195-764q54-54 127-85t158-31q75 0 140 24t117 66l-43 43q-44-35-98-54t-116-19q-145 0-242.5 97.5T140-480q0 145 97.5 242.5T480-140q145 0 242.5-97.5T820-480q0-30-4.5-58.5T802-594l46-46q16 37 24 77t8 83q0 85-31 158t-85 127q-54 54-127 84.5T480-80Zm-59-218L256-464l45-45 120 120 414-414 46 45-460 460Z';

type Grupo = 'ATRASADA' | 'HOJE' | 'PROXIMA';

const GRUPOS: { id: Grupo; titulo: string }[] = [
  { id: 'ATRASADA', titulo: 'Atrasadas' },
  { id: 'HOJE', titulo: 'Hoje' },
  { id: 'PROXIMA', titulo: 'Próximas' },
];

/** Tarefas de prospecção e follow-up em aberto, de todos os leads: atrasadas, de hoje e próximas. */
@Component({
  selector: 'app-tarefas-de-vendas',
  imports: [DatePipe, RouterLink, MatButtonModule, MatChipsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="barra">
      <mat-chip-listbox
        aria-label="De quem"
        [value]="minhas() ? 'MINHAS' : 'TODAS'"
        (change)="filtrar($event.value === 'MINHAS')"
      >
        <mat-chip-option value="MINHAS">Minhas tarefas</mat-chip-option>
        <mat-chip-option value="TODAS">Do time todo</mat-chip-option>
      </mat-chip-listbox>
    </div>

    @switch (estado()) {
      @case ('carregando') {
        <div class="esqueleto" aria-busy="true" aria-label="Carregando as tarefas"></div>
      }
      @case ('erro') {
        <p class="alerta" role="alert">
          Não foi possível carregar as tarefas.
          <button mat-button type="button" (click)="carregar()">Tentar de novo</button>
        </p>
      }
      @default {
        @if (tarefas().length === 0) {
          <div class="cartao vazio">
            <p>Nenhuma tarefa em aberto{{ minhas() ? ' com você' : '' }}.</p>
            <p class="dica">
              Crie tarefas de ligação, mensagem ou reunião pela ficha de cada lead, no Funil.
            </p>
          </div>
        }
        @for (g of grupos(); track g.id) {
          @if (g.tarefas.length) {
            <section class="cartao grupo" [attr.aria-labelledby]="'g-' + g.id">
              <h2 [id]="'g-' + g.id" [class.ruim]="g.id === 'ATRASADA'">
                {{ g.titulo }} <span class="contagem">{{ g.tarefas.length }}</span>
              </h2>
              <ul>
                @for (t of g.tarefas; track t.id) {
                  <li>
                    @if (podeEditar) {
                      <button
                        mat-icon-button
                        type="button"
                        class="concluir"
                        (click)="concluir(t)"
                        [attr.aria-label]="'Concluir: ' + t.titulo"
                      >
                        <svg viewBox="0 -960 960 960" aria-hidden="true">
                          <path fill="currentColor" [attr.d]="iconeConcluir" />
                        </svg>
                      </button>
                    }
                    <div class="texto">
                      <span class="titulo">{{ t.titulo }}</span>
                      <span class="meta">
                        {{ tipos[t.tipo] }} ·
                        <span [class.ruim]="g.id === 'ATRASADA'">{{
                          t.venceEm | date: (g.id === 'PROXIMA' ? 'EEE dd/MM HH:mm' : 'HH:mm')
                        }}</span>
                        @if (g.id === 'ATRASADA') {
                          ({{ t.venceEm | date: 'dd/MM' }})
                        }
                        @if (!minhas()) {
                          · {{ t.responsavel?.nome ?? 'Sem responsável' }}
                        }
                      </span>
                    </div>
                    @if (t.lead; as l) {
                      <a class="lead" [routerLink]="['/vendas/leads', l.id]">
                        {{ l.nome }}
                        @if (l.empresa) {
                          <span class="empresa">, {{ l.empresa }}</span>
                        }
                        <span class="badge">{{ estagios[l.estagio] }}</span>
                      </a>
                    }
                  </li>
                }
              </ul>
            </section>
          }
        }
      }
    }
  `,
  styles: `
    .barra {
      margin-bottom: 16px;
    }
    .vazio {
      text-align: center;
      color: var(--ink-2);
    }
    .dica {
      font-size: 0.875rem;
    }
    .grupo {
      padding: 16px 20px;
      margin-bottom: 16px;
    }
    h2 {
      margin: 0 0 8px;
    }
    .contagem {
      font-size: 0.8125rem;
      color: var(--ink-2);
      font-weight: 400;
      margin-left: 4px;
    }
    .ruim {
      color: var(--perigo);
    }
    ul {
      list-style: none;
      margin: 0;
      padding: 0;
    }
    li {
      display: flex;
      align-items: center;
      gap: 8px;
      padding: 6px 0;
      border-top: 1px solid var(--line);
      flex-wrap: wrap;
    }
    li:first-child {
      border-top: 0;
    }
    .concluir {
      color: var(--ok);
      flex: none;
    }
    .concluir svg {
      width: 24px;
      height: 24px;
    }
    .texto {
      display: flex;
      flex-direction: column;
      flex: 1 1 260px;
      min-width: 0;
    }
    .titulo {
      font-weight: 600;
    }
    .meta {
      font-size: 0.8125rem;
      color: var(--ink-2);
    }
    .lead {
      color: var(--ink);
      text-decoration: none;
      display: flex;
      align-items: center;
      gap: 8px;
      flex-wrap: wrap;
    }
    .lead:hover {
      color: var(--brand-dark);
      text-decoration: underline;
    }
    .empresa {
      color: var(--ink-2);
    }
    .badge {
      font-size: 0.75rem;
    }
    @media (max-width: 599.98px) {
      .lead {
        padding-left: 48px;
      }
    }
  `,
})
export class TarefasDeVendas {
  private readonly api = inject(VendasApi);
  private readonly acoes = inject(AcoesDeVendas);
  private readonly router = inject(Router);
  protected readonly podeEditar = inject(Sessao).pode('vendas:editar');
  protected readonly tipos = TIPOS_DE_TAREFA;
  /** Material Symbols “task_alt”. */
  protected readonly iconeConcluir = ICONE_CONCLUIR;
  protected readonly estagios = ESTAGIOS_DO_LEAD;
  protected readonly tarefas = signal<Tarefa[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  /** Começa nas minhas tarefas: é a lista de trabalho do dia. ?de=time mostra as do time. */
  protected readonly minhas = signal(
    inject(ActivatedRoute).snapshot.queryParamMap.get('de') !== 'time',
  );

  protected readonly grupos = computed(() => {
    const agora = new Date();
    return GRUPOS.map((g) => ({
      ...g,
      tarefas: this.tarefas().filter((t) => prazo(t.venceEm, agora) === g.id),
    }));
  });

  constructor() {
    this.carregar();
  }

  protected filtrar(minhas: boolean): void {
    this.minhas.set(minhas);
    this.router.navigate([], { queryParams: { de: minhas ? null : 'time' }, replaceUrl: true });
    this.carregar();
  }

  carregar(): void {
    this.estado.set('carregando');
    this.api.tarefas(this.minhas() ? 'eu' : null).subscribe({
      next: (t) => {
        this.tarefas.set(t);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }

  protected concluir(t: Tarefa): void {
    this.acoes
      .concluir(t)
      .subscribe(() => this.tarefas.update((l) => l.filter((x) => x.id !== t.id)));
  }
}
