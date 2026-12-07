import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { RouterLink } from '@angular/router';
import { Contato, Empresa, MinhaEmpresaApi, Sessao, formatarDocumento, pendenciasDoCadastro } from '@performa/shared';
import { forkJoin } from 'rxjs';

/** "O que falta eu fazer?": progresso e um cartão por pendência, pensado para o celular. */
@Component({
  selector: 'app-inicio',
  imports: [RouterLink, MatButtonModule, MatProgressBarModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @switch (estado()) {
      @case ('carregando') {
        <div class="esqueleto" aria-busy="true" aria-label="Carregando"></div>
      }
      @case ('erro') {
        <p class="alerta" role="alert">Não foi possível carregar seus dados. Tente de novo em instantes.</p>
      }
      @default {
        @if (empresa(); as e) {
          <h1>{{ e.nomeFantasia || e.razaoSocial }}</h1>
          <p class="doc">{{ e.tipoPessoa === 'PJ' ? 'CNPJ' : 'CPF' }} {{ doc(e.documento) }}</p>

          <section class="progresso" aria-labelledby="t-progresso">
            <h2 id="t-progresso">Seu cadastro</h2>
            <mat-progress-bar mode="determinate" [value]="percentual()" aria-label="Progresso do cadastro" />
            <p>{{ prontos() }} de {{ pendencias().length }} itens prontos</p>
          </section>

          @if (abertas().length) {
            <ul class="cartoes">
              <!-- Um botão principal só: a próxima pendência. As outras ficam com botão de contorno. -->
              @for (p of abertas(); track p.id; let primeira = $first) {
                <li class="cartao" [class.proxima]="primeira">
                  @if (primeira) { <p class="etiqueta">Próximo passo</p> }
                  <h3>{{ p.rotulo }}</h3>
                  <p>{{ p.acao }}.</p>
                  @if (podeEditar()) {
                    @if (primeira) {
                      <a mat-flat-button [routerLink]="p.onde === 'empresa' ? '/empresa' : '/contatos'" [fragment]="p.campo">
                        {{ p.onde === 'empresa' ? 'Completar agora' : 'Ir para contatos' }}
                      </a>
                    } @else {
                      <a mat-stroked-button [routerLink]="p.onde === 'empresa' ? '/empresa' : '/contatos'" [fragment]="p.campo">
                        {{ p.onde === 'empresa' ? 'Completar' : 'Ir para contatos' }}
                      </a>
                    }
                  }
                </li>
              }
            </ul>
            @if (!podeEditar()) {
              <p class="nota">Quem administra a conta da sua empresa consegue completar estes itens.</p>
            }
          } @else {
            <div class="cartao pronto">
              <h3>Cadastro completo</h3>
              <p>Obrigado! Em breve você confere e assina seu contrato por aqui.</p>
            </div>
          }
        }
      }
    }
  `,
  styles: `
    h1 { margin-bottom: 4px; }
    .doc { margin: 0 0 20px; color: var(--ink-2); }
    .progresso { margin-bottom: 20px; }
    .progresso h2 { margin: 0 0 8px; font-size: 1rem; }
    .progresso p { margin: 8px 0 0; color: var(--ink-2); font-size: .925rem; }
    .cartoes { display: grid; gap: 12px; margin: 0; padding: 0; list-style: none; }
    .cartao { padding: 16px; }
    h3 { margin: 0 0 4px; font-size: 1.05rem; }
    .cartao p { margin: 0 0 12px; color: var(--ink-2); }
    .cartao a { width: 100%; min-height: 44px; }
    .pronto { border-color: var(--ok); }
    .proxima { border-color: var(--brand-dark); }
    .etiqueta { margin: 0 0 4px !important; font-size: .8125rem; font-weight: 700; color: var(--brand-dark) !important; text-transform: uppercase; letter-spacing: .04em; }
    .nota { color: var(--ink-2); }
    @media (min-width: 600px) { .cartao a { width: auto; } }
  `,
})
export class Inicio {
  private readonly sessao = inject(Sessao);
  protected readonly empresa = signal<Empresa | null>(null);
  protected readonly contatos = signal<Contato[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly doc = formatarDocumento;
  protected readonly podeEditar = computed(() => this.sessao.pode('minha-empresa:editar'));
  protected readonly pendencias = computed(() => {
    const e = this.empresa();
    return e ? pendenciasDoCadastro(e, this.contatos()) : [];
  });
  protected readonly abertas = computed(() => this.pendencias().filter((p) => !p.ok));
  protected readonly prontos = computed(() => this.pendencias().length - this.abertas().length);
  protected readonly percentual = computed(() =>
    this.pendencias().length ? Math.round((100 * this.prontos()) / this.pendencias().length) : 0,
  );

  constructor() {
    const api = inject(MinhaEmpresaApi);
    forkJoin([api.buscar(), api.contatos.listar()]).subscribe({
      next: ([e, c]) => {
        this.empresa.set(e);
        this.contatos.set(c);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
