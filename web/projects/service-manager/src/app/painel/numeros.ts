import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { RouterLink } from '@angular/router';
import {
  ESTAGIOS,
  IdDePendencia,
  NumerosDoPainel,
  PENDENCIAS,
  PERIODOS_DO_PAINEL,
  PainelApi,
  PeriodoDoPainel,
  formatarMoeda,
  linhasDoFunil as funil,
} from '@performa/shared';

const CHAVE_PERIODO = 'pf.painel.periodo';

/**
 * Aba Números do início: o ciclo de vida no período escolhido. Funil com o tempo em cada estágio (onde o ciclo
 * emperra), o que trava o cadastro, contratos, base de clientes e, para quem pode, a receita contratada.
 */
@Component({
  selector: 'app-numeros-do-painel',
  imports: [RouterLink, MatButtonModule, MatButtonToggleModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './numeros.html',
  styleUrl: './numeros.scss',
})
export class NumerosDoPainelTela {
  private readonly api = inject(PainelApi);
  protected readonly numeros = signal<NumerosDoPainel | null>(null);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly periodo = signal<PeriodoDoPainel>(lerPeriodo());

  protected readonly periodos = PERIODOS_DO_PAINEL;
  protected readonly estagios = ESTAGIOS;
  protected readonly moeda = formatarMoeda;
  protected readonly nomesDasPendencias = PENDENCIAS;

  protected readonly linhas = computed(() => {
    const n = this.numeros();
    return n ? funil(n) : [];
  });
  protected readonly pendencias = computed(() => {
    const n = this.numeros();
    if (!n) return [];
    const ids = Object.keys(PENDENCIAS) as IdDePendencia[];
    const maior = Math.max(1, ...ids.map((id) => n.pendencias[id] ?? 0));
    return ids
      .map((id) => ({ id, rotulo: PENDENCIAS[id], total: n.pendencias[id] ?? 0 }))
      .map((p) => ({ ...p, largura: Math.round((p.total / maior) * 100) }))
      .sort((a, b) => b.total - a.total);
  });

  constructor() {
    this.carregar();
  }

  protected carregar(): void {
    this.estado.set('carregando');
    this.api.numeros(this.periodo()).subscribe({
      next: (n) => {
        this.numeros.set(n);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }

  protected trocarPeriodo(p: PeriodoDoPainel | null | undefined): void {
    if (!p || p === this.periodo()) return;
    this.periodo.set(p);
    try {
      localStorage.setItem(CHAVE_PERIODO, String(p));
    } catch {
      // Sem armazenamento local: vale só para esta visita.
    }
    this.carregar();
  }

  protected rotuloDoPeriodo(p: PeriodoDoPainel): string {
    return p === 365 ? 'Ano' : `${p} dias`;
  }

  protected dias(v: number | null | undefined): string {
    if (v === null || v === undefined) return '—';
    const texto = v.toLocaleString('pt-BR', { maximumFractionDigits: 1 });
    return `${texto} ${v === 1 ? 'dia' : 'dias'}`;
  }
}

function lerPeriodo(): PeriodoDoPainel {
  try {
    const salvo = Number(localStorage.getItem(CHAVE_PERIODO));
    return (PERIODOS_DO_PAINEL as readonly number[]).includes(salvo) ? (salvo as PeriodoDoPainel) : 30;
  } catch {
    return 30;
  }
}
