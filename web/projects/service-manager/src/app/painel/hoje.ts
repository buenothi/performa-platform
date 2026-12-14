import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { toSignal } from '@angular/core/rxjs-interop';
import { BreakpointObserver } from '@angular/cdk/layout';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { RouterLink } from '@angular/router';
import { map } from 'rxjs';
import {
  COM_QUEM,
  ESTAGIOS,
  EmpresaNoPainel,
  FiltroDoPainel as Filtro,
  PENDENCIAS,
  PROXIMOS_PASSOS,
  Painel,
  PainelApi,
  Sessao,
  NomesDoTime,
  passaNoFiltro as passa,
} from '@performa/shared';

export type Escopo = 'MINHAS' | 'TIME';

const CHAVE_ESCOPO = 'pf.painel.escopo';

/**
 * Aba Hoje do início: o que precisa de alguém agora. Contadores do que está atrasado no topo (cada um filtra a lista)
 * e a lista de empresas no ciclo, da parada há mais tempo para a mais recente. "Minhas" mostra só as empresas de que
 * a pessoa é responsável; "Time", todas.
 */
@Component({
  selector: 'app-hoje-no-painel',
  imports: [DatePipe, RouterLink, MatButtonModule, MatButtonToggleModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './hoje.html',
  styleUrl: './hoje.scss',
})
export class HojeNoPainel {
  protected readonly sessao = inject(Sessao);
  protected readonly time = inject(NomesDoTime);
  private readonly api = inject(PainelApi);
  protected readonly painel = signal<Painel | null>(null);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly filtro = signal<Filtro>('TODAS');
  protected readonly escopo = signal<Escopo>(lerEscopo());

  protected readonly estagios = ESTAGIOS;
  protected readonly comQuem = COM_QUEM;
  protected readonly passos = PROXIMOS_PASSOS;
  protected readonly nomesDasPendencias = PENDENCIAS;

  protected readonly estreito = toSignal(
    inject(BreakpointObserver).observe('(max-width: 640px)').pipe(map((r) => r.matches)),
    { initialValue: false },
  );

  protected readonly limites = computed(() => this.painel()?.limites ?? { diasParada: 14, diasSemAceite: 7 });
  private readonly todas = computed(() => this.painel()?.empresas ?? []);
  protected readonly minhas = computed(() => {
    const eu = this.sessao.me()?.usuarioId;
    return this.todas().filter((e) => !!eu && e.responsavelId === eu);
  });
  /** Empresas do escopo escolhido; os contadores e a lista partem daqui. */
  protected readonly doEscopo = computed(() => (this.escopo() === 'MINHAS' ? this.minhas() : this.todas()));
  protected readonly contagem = computed(() => {
    const l = this.limites();
    const lista = this.doEscopo();
    const conta = (f: Filtro) => lista.filter((e) => passa(e, f, l)).length;
    return {
      SEM_ACEITE: conta('SEM_ACEITE'),
      PARADAS: conta('PARADAS'),
      CLIENTE: conta('CLIENTE'),
      TIME: conta('TIME'),
      // Sem responsável só faz sentido olhando o time todo.
      SEM_RESPONSAVEL: this.todas().filter((e) => !e.responsavelId).length,
    };
  });
  protected readonly visiveis = computed(() => {
    const f = this.filtro();
    const l = this.limites();
    return this.doEscopo().filter((e) => passa(e, f, l));
  });

  constructor() {
    this.carregar();
  }

  protected carregar(): void {
    this.estado.set('carregando');
    this.api.buscar().subscribe({
      next: (p) => {
        this.painel.set(p);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }

  protected trocarEscopo(e: Escopo | null | undefined): void {
    const novo = e ?? 'MINHAS';
    this.escopo.set(novo);
    if (novo === 'MINHAS' && this.filtro() === 'SEM_RESPONSAVEL') this.filtro.set('TODAS');
    try {
      localStorage.setItem(CHAVE_ESCOPO, novo);
    } catch {
      // Sem armazenamento local: o escopo vale só para esta visita.
    }
  }

  /** Clicar no contador liga o filtro; clicar de novo desliga. */
  protected alternar(f: Filtro): void {
    if (f === 'SEM_RESPONSAVEL' && this.escopo() === 'MINHAS') this.trocarEscopo('TIME');
    this.filtro.set(this.filtro() === f ? 'TODAS' : f);
  }

  protected pendenciasPorExtenso(e: EmpresaNoPainel): string {
    return e.pendencias.map((p) => this.nomesDasPendencias[p]).join(', ');
  }

  protected dias(n: number): string {
    return `${n} ${n === 1 ? 'dia' : 'dias'}`;
  }
}

function lerEscopo(): Escopo {
  try {
    return localStorage.getItem(CHAVE_ESCOPO) === 'TIME' ? 'TIME' : 'MINHAS';
  } catch {
    return 'MINHAS';
  }
}
