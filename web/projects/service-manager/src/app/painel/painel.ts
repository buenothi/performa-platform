import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { toSignal } from '@angular/core/rxjs-interop';
import { BreakpointObserver } from '@angular/cdk/layout';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { RouterLink } from '@angular/router';
import { map } from 'rxjs';
import {
  COM_QUEM,
  ESTAGIOS,
  EmpresaNoPainel,
  Estagio,
  Icone,
  PENDENCIAS,
  PROXIMOS_PASSOS,
  Painel,
  PainelApi,
  Sessao,
} from '@performa/shared';

type Filtro = 'TODAS' | 'CLIENTE' | 'TIME' | 'PARADAS';

/** Dias sem nenhuma alteração para a empresa contar como parada. */
const DIAS_PARADA = 14;

/**
 * Primeira tela do time: "o que está parado e com quem?". Uma linha por empresa ainda no ciclo (Lead a Onboarding),
 * da parada há mais tempo para a mais recente, com as pendências do cadastro e o próximo passo.
 */
@Component({
  selector: 'app-painel',
  imports: [DatePipe, RouterLink, MatButtonModule, MatChipsModule, Icone],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './painel.html',
  styleUrl: './painel.scss',
})
export class PainelDoTime {
  protected readonly sessao = inject(Sessao);
  private readonly api = inject(PainelApi);
  protected readonly painel = signal<Painel | null>(null);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly filtro = signal<Filtro>('TODAS');

  protected readonly estagios = ESTAGIOS;
  protected readonly ordemDosEstagios = Object.keys(ESTAGIOS) as Estagio[];
  protected readonly comQuem = COM_QUEM;
  protected readonly passos = PROXIMOS_PASSOS;
  protected readonly nomesDasPendencias = PENDENCIAS;
  protected readonly diasParada = DIAS_PARADA;

  protected readonly estreito = toSignal(
    inject(BreakpointObserver).observe('(max-width: 640px)').pipe(map((r) => r.matches)),
    { initialValue: false },
  );

  protected readonly empresas = computed(() => this.painel()?.empresas ?? []);
  protected readonly paradas = computed(() => this.empresas().filter((e) => e.diasParada >= DIAS_PARADA).length);
  protected readonly visiveis = computed(() => {
    const f = this.filtro();
    return this.empresas().filter((e) =>
      f === 'TODAS' ? true : f === 'PARADAS' ? e.diasParada >= DIAS_PARADA : e.comQuem === f,
    );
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

  protected filtrar(f: Filtro | null | undefined): void {
    this.filtro.set(f ?? 'TODAS');
  }

  protected pendenciasPorExtenso(e: EmpresaNoPainel): string {
    return e.pendencias.map((p) => this.nomesDasPendencias[p]).join(', ');
  }
}
