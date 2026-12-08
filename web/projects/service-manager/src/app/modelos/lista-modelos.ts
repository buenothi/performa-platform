import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { ModeloResumo, ModelosApi, Sessao } from '@performa/shared';

/** Modelos de contrato: o texto que o jurídico mantém e o comercial usa. */
@Component({
  selector: 'app-lista-modelos',
  imports: [DatePipe, RouterLink, MatButtonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="cabecalho">
      <div>
        <h1>Modelos de contrato</h1>
        <p class="mudo">O contrato de cada cliente sai de um modelo publicado, preenchido com os dados do cadastro.</p>
      </div>
      @if (sessao.pode('modelos:editar')) {
        <a mat-flat-button routerLink="/modelos/novo">Novo modelo</a>
      }
    </div>

    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando modelos"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar os modelos. Tente de novo em instantes.</p> }
      @default {
        @if (modelos().length === 0) {
          <div class="cartao vazio">
            <p>Nenhum modelo ainda. Crie o contrato padrão da Performa: o editor já começa com um texto de partida.</p>
            @if (sessao.pode('modelos:editar')) { <a mat-flat-button routerLink="/modelos/novo">Novo modelo</a> }
          </div>
        } @else {
          <ul class="lista">
            @for (m of modelos(); track m.id) {
              <li class="cartao">
                <a class="nome" [routerLink]="['/modelos', m.id]">{{ m.nome }}</a>
                @if (m.descricao) { <p class="mudo">{{ m.descricao }}</p> }
                <p class="situacao">
                  @if (m.versaoPublicada) {
                    <span class="badge ok">Versão {{ m.versaoPublicada }} publicada</span>
                    <span class="mudo">em {{ m.publicadaEm | date: 'dd/MM/yyyy' }}</span>
                  } @else {
                    <span class="badge alerta-leve">Nunca publicado</span>
                  }
                  @if (m.temRascunho && m.versaoPublicada) { <span class="badge">Alterações não publicadas</span> }
                </p>
              </li>
            }
          </ul>
        }
      }
    }
  `,
  styles: `
    .cabecalho { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-start; justify-content: space-between; margin-bottom: 16px; }
    .cabecalho h1 { margin: 0 0 4px; }
    .mudo { color: var(--ink-2); margin: 0; }
    .vazio { text-align: center; color: var(--ink-2); }
    .lista { list-style: none; margin: 0; padding: 0; display: grid; gap: 12px; }
    .lista .cartao { padding: 16px 20px; }
    .nome { font-weight: 600; font-size: 1.05rem; color: var(--ink); text-decoration: none; }
    .nome:hover { text-decoration: underline; }
    .situacao { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; margin: 8px 0 0; }
  `,
})
export class ListaModelos {
  protected readonly sessao = inject(Sessao);
  protected readonly modelos = signal<ModeloResumo[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');

  constructor() {
    inject(ModelosApi).listar().subscribe({
      next: (l) => {
        this.modelos.set(l);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
