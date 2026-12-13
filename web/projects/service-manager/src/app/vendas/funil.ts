import { CdkDrag, CdkDragDrop, CdkDropList, CdkDropListGroup } from '@angular/cdk/drag-drop';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import {
  CANAIS,
  Canal,
  ESTAGIOS_DO_LEAD,
  EstagioDoLead,
  FUNIL,
  Lead,
  Sessao,
  VendasApi,
  diasDesde,
  formatarMoeda,
  mensagemDeErro,
  opcoes,
} from '@performa/shared';

import { AcoesDeVendas } from './acoes-de-vendas';
import { CartaoLead } from './cartao-lead';

/** Ganho e Perdido mostram só os recentes, para o quadro não crescer sem fim. */
const DIAS_ENCERRADOS = 30;

/**
 * Funil de vendas em quadro (kanban): uma coluna por estágio, cartões arrastáveis. Filtros por canal,
 * responsável e busca ficam na URL, para voltar da ficha do lead com o quadro como estava.
 */
@Component({
  selector: 'app-funil',
  imports: [
    CdkDropListGroup,
    CdkDropList,
    CdkDrag,
    ReactiveFormsModule,
    MatButtonModule,
    MatChipsModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    CartaoLead,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="barra">
      <div class="filtros">
        <mat-form-field class="busca">
          <mat-label>Buscar</mat-label>
          <input
            matInput
            [formControl]="busca"
            placeholder="Nome, empresa, e-mail ou campanha"
            autocomplete="off"
          />
        </mat-form-field>
        <mat-form-field class="canal">
          <mat-label>Canal</mat-label>
          <mat-select [value]="canal()" (selectionChange)="filtrarCanal($event.value)">
            <mat-option [value]="null">Todos os canais</mat-option>
            @for (c of canais; track c[0]) {
              <mat-option [value]="c[0]">{{ c[1] }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
        <mat-chip-listbox
          aria-label="De quem"
          [value]="meus() ? 'MEUS' : 'TODOS'"
          (change)="filtrarMeus($event.value === 'MEUS')"
        >
          <mat-chip-option value="TODOS">Todos</mat-chip-option>
          <mat-chip-option value="MEUS">Meus leads</mat-chip-option>
        </mat-chip-listbox>
      </div>
      @if (podeEditar) {
        <button mat-flat-button type="button" (click)="novo()">Novo lead</button>
      }
    </div>

    @switch (estado()) {
      @case ('carregando') {
        <div class="esqueleto" aria-busy="true" aria-label="Carregando o funil"></div>
      }
      @case ('erro') {
        <p class="alerta" role="alert">
          Não foi possível carregar o funil.
          <button mat-button type="button" (click)="carregar()">Tentar de novo</button>
        </p>
      }
      @default {
        <dl class="numeros">
          <div>
            <dt>Em aberto</dt>
            <dd>{{ resumo().abertos }}</dd>
          </div>
          <div>
            <dt>Valor em aberto</dt>
            <dd>{{ moeda(resumo().valorAberto) }}/mês</dd>
          </div>
          <div>
            <dt>Com tarefa atrasada</dt>
            <dd [class.ruim]="resumo().atrasados > 0">{{ resumo().atrasados }}</dd>
          </div>
          <div>
            <dt>Ganhos em {{ diasEncerrados }} dias</dt>
            <dd>{{ resumo().ganhos }}</dd>
          </div>
          <div>
            <dt>Conversão em {{ diasEncerrados }} dias</dt>
            <dd>{{ resumo().conversao }}</dd>
          </div>
        </dl>

        <p class="dica">Arraste o cartão para mudar o estágio, ou use o menu do cartão.</p>
        <div class="quadro" cdkDropListGroup>
          @for (col of colunas(); track col.estagio) {
            <section
              class="coluna"
              [class.encerrada]="col.estagio === 'GANHO' || col.estagio === 'PERDIDO'"
              [attr.aria-labelledby]="'col-' + col.estagio"
            >
              <header>
                <h2 [id]="'col-' + col.estagio">
                  {{ rotulos[col.estagio] }} <span class="contagem">{{ col.leads.length }}</span>
                </h2>
                @if (col.valor > 0) {
                  <span class="total">{{ moeda(col.valor) }}</span>
                }
                @if (col.estagio === 'GANHO' || col.estagio === 'PERDIDO') {
                  <span class="total">últimos {{ diasEncerrados }} dias</span>
                }
              </header>
              <div
                class="lista"
                cdkDropList
                [cdkDropListData]="col.estagio"
                [cdkDropListDisabled]="!podeEditar"
                (cdkDropListDropped)="soltar($event)"
                role="list"
              >
                @for (l of col.leads; track l.id) {
                  <app-cartao-lead
                    role="listitem"
                    cdkDrag
                    [cdkDragData]="l"
                    [cdkDragStartDelay]="{ touch: 300, mouse: 0 }"
                    [cdkDragDisabled]="!podeEditar || !!l.empresaId"
                    [lead]="l"
                    [podeEditar]="podeEditar && !l.empresaId"
                    (mover)="mover(l, $event)"
                  />
                } @empty {
                  <p class="vazia">Nenhum lead</p>
                }
              </div>
            </section>
          }
        </div>
      }
    }
  `,
  styles: `
    .barra {
      display: flex;
      flex-wrap: wrap;
      gap: 12px;
      align-items: center;
      justify-content: space-between;
      margin-bottom: 12px;
    }
    .filtros {
      display: flex;
      flex-wrap: wrap;
      gap: 12px;
      align-items: center;
      flex: 1;
    }
    .busca {
      flex: 1 1 240px;
      max-width: 360px;
    }
    .canal {
      flex: 0 1 200px;
    }
    .numeros {
      display: flex;
      flex-wrap: wrap;
      gap: 8px 24px;
      margin: 0 0 8px;
      padding: 12px 16px;
      background: #fff;
      border: 1px solid var(--line);
      border-radius: var(--radius);
    }
    .numeros div {
      display: flex;
      flex-direction: column;
    }
    .numeros dt {
      font-size: 0.75rem;
      color: var(--ink-2);
    }
    .numeros dd {
      margin: 0;
      font-size: 1.125rem;
      font-weight: 700;
      font-variant-numeric: tabular-nums;
    }
    .numeros dd.ruim {
      color: var(--perigo);
    }
    .dica {
      margin: 0 0 8px;
      font-size: 0.8125rem;
      color: var(--ink-2);
    }
    .quadro {
      display: flex;
      gap: 12px;
      overflow-x: auto;
      padding-bottom: 12px;
      scroll-snap-type: x proximity;
      align-items: flex-start;
    }
    .coluna {
      flex: 0 0 260px;
      background: #eceef1;
      border-radius: var(--radius);
      padding: 10px;
      scroll-snap-align: start;
      display: flex;
      flex-direction: column;
      max-height: calc(100vh - 260px);
      min-height: 200px;
    }
    .coluna.encerrada {
      background: #f1f2f4;
    }
    header {
      display: flex;
      justify-content: space-between;
      align-items: baseline;
      gap: 8px;
      padding: 2px 4px 8px;
      flex-wrap: wrap;
    }
    h2 {
      margin: 0;
      font-size: 0.9375rem;
    }
    .contagem {
      display: inline-block;
      min-width: 22px;
      padding: 0 6px;
      margin-left: 4px;
      border-radius: 999px;
      background: #fff;
      font-size: 0.75rem;
      text-align: center;
      color: var(--ink-2);
    }
    .total {
      font-size: 0.75rem;
      color: var(--ink-2);
      font-variant-numeric: tabular-nums;
    }
    .lista {
      display: flex;
      flex-direction: column;
      gap: 8px;
      min-height: 60px;
      overflow-y: auto;
      flex: 1;
      padding: 2px;
    }
    .vazia {
      margin: 8px 4px;
      color: var(--ink-2);
      font-size: 0.8125rem;
    }
    app-cartao-lead.cdk-drag {
      cursor: grab;
    }
    app-cartao-lead.cdk-drag-disabled {
      cursor: default;
    }
    .cdk-drag-placeholder {
      opacity: 0.35;
    }
    .cdk-drag-animating,
    .lista.cdk-drop-list-dragging app-cartao-lead:not(.cdk-drag-placeholder) {
      transition: transform 200ms ease;
    }
    .lista.cdk-drop-list-receiving {
      outline: 2px dashed var(--brand);
      outline-offset: -2px;
      border-radius: 10px;
    }
    @media (max-width: 599.98px) {
      .coluna {
        flex-basis: 82vw;
        max-height: none;
      }
      .busca,
      .canal {
        max-width: none;
        flex-basis: 100%;
      }
    }
  `,
})
export class Funil {
  private readonly api = inject(VendasApi);
  private readonly acoes = inject(AcoesDeVendas);
  private readonly router = inject(Router);
  private readonly aviso = inject(MatSnackBar);
  private readonly sessao = inject(Sessao);
  private readonly params = inject(ActivatedRoute).snapshot.queryParamMap;

  protected readonly podeEditar = this.sessao.pode('vendas:editar');
  protected readonly canais = opcoes(CANAIS);
  protected readonly rotulos = ESTAGIOS_DO_LEAD;
  protected readonly moeda = formatarMoeda;
  protected readonly diasEncerrados = DIAS_ENCERRADOS;

  protected readonly leads = signal<Lead[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly canal = signal<Canal | null>(
    (this.params.get('canal') as Canal | null) || null,
  );
  protected readonly meus = signal(this.params.get('responsavel') === 'eu');
  protected readonly busca = new FormControl(this.params.get('busca') ?? '', { nonNullable: true });

  protected readonly colunas = computed(() => {
    const todos = this.leads();
    return FUNIL.map((estagio) => {
      const encerrado = estagio === 'GANHO' || estagio === 'PERDIDO';
      const leads = todos.filter(
        (l) =>
          l.estagio === estagio && (!encerrado || diasDesde(l.estagioDesde) <= DIAS_ENCERRADOS),
      );
      // Em aberto: quem tem tarefa atrasada ou mais próxima primeiro; sem tarefa, o mais parado primeiro.
      leads.sort((a, b) =>
        encerrado
          ? b.estagioDesde.localeCompare(a.estagioDesde)
          : (a.proximaTarefaEm ?? '9').localeCompare(b.proximaTarefaEm ?? '9') ||
            a.estagioDesde.localeCompare(b.estagioDesde),
      );
      return {
        estagio,
        leads,
        valor: encerrado ? 0 : leads.reduce((s, l) => s + (l.valorEstimado ?? 0), 0),
      };
    });
  });

  protected readonly resumo = computed(() => {
    const todos = this.leads();
    const abertos = todos.filter((l) => l.estagio !== 'GANHO' && l.estagio !== 'PERDIDO');
    const recentes = (e: EstagioDoLead) =>
      todos.filter((l) => l.estagio === e && diasDesde(l.estagioDesde) <= DIAS_ENCERRADOS).length;
    const ganhos = recentes('GANHO');
    const perdidos = recentes('PERDIDO');
    return {
      abertos: abertos.length,
      valorAberto: abertos.reduce((s, l) => s + (l.valorEstimado ?? 0), 0),
      atrasados: abertos.filter((l) => l.tarefasAtrasadas > 0).length,
      ganhos,
      conversao:
        ganhos + perdidos === 0 ? '—' : `${Math.round((100 * ganhos) / (ganhos + perdidos))}%`,
    };
  });

  constructor() {
    this.carregar();
    this.busca.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => this.aplicarFiltros());
  }

  protected filtrarCanal(c: Canal | null): void {
    this.canal.set(c);
    this.aplicarFiltros();
  }

  protected filtrarMeus(meus: boolean): void {
    this.meus.set(meus);
    this.aplicarFiltros();
  }

  private aplicarFiltros(): void {
    this.router.navigate([], {
      queryParams: {
        canal: this.canal(),
        responsavel: this.meus() ? 'eu' : null,
        busca: this.busca.value.trim() || null,
      },
      replaceUrl: true,
    });
    this.carregar();
  }

  carregar(): void {
    this.estado.set('carregando');
    this.api
      .leads({
        canal: this.canal(),
        responsavel: this.meus() ? 'eu' : null,
        busca: this.busca.value,
      })
      .subscribe({
        next: (l) => {
          this.leads.set(l);
          this.estado.set('ok');
        },
        error: () => this.estado.set('erro'),
      });
  }

  protected novo(): void {
    this.acoes
      .editarLead(null)
      .subscribe((l) => this.leads.update((todos) => [{ ...l }, ...todos]));
  }

  protected soltar(evento: CdkDragDrop<EstagioDoLead, EstagioDoLead, Lead>): void {
    if (evento.previousContainer === evento.container) return;
    this.mover(evento.item.data, evento.container.data);
  }

  /** Muda o estágio já no quadro e desfaz se a API recusar. Ganho oferece cadastrar a empresa em seguida. */
  protected mover(lead: Lead, estagio: EstagioDoLead): void {
    const anterior = lead;
    if (estagio !== 'PERDIDO')
      this.trocar({ ...lead, estagio, estagioDesde: new Date().toISOString() });
    this.acoes.mover(lead, estagio).subscribe({
      next: (salvo) => {
        this.trocar({
          ...salvo,
          proximaTarefaEm: lead.proximaTarefaEm,
          tarefasAbertas: lead.tarefasAbertas,
          tarefasAtrasadas: lead.tarefasAtrasadas,
        });
        if (estagio === 'GANHO' && this.sessao.pode('clientes:criar')) {
          this.aviso
            .open(
              `${salvo.nome} ganho! Cadastre a empresa para começar o onboarding.`,
              'Cadastrar empresa',
              { duration: 10000 },
            )
            .onAction()
            .subscribe(() =>
              this.router.navigate(['/empresas/nova'], { queryParams: { lead: salvo.id } }),
            );
        }
      },
      error: (e) => {
        this.trocar(anterior);
        this.aviso.open(mensagemDeErro(e, 'Não foi possível mudar o estágio.'), 'Ok');
      },
    });
  }

  private trocar(lead: Lead): void {
    this.leads.update((todos) => todos.map((l) => (l.id === lead.id ? lead : l)));
  }
}
