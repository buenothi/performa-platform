import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import {
  ATALHOS_DE_LINK,
  PAGINA_DE_CAPTURA,
  ParticipanteDoRodizio,
  PessoaDoTime,
  Sessao,
  TimeApi,
  VendasApi,
  enderecoDoSmartCloud,
  linkDeCaptura,
  mensagemDeErro,
} from '@performa/shared';
import { forkJoin } from 'rxjs';

/**
 * Vendas &gt; Captura: o link da página pública (Smart Cloud /conhecer) com os UTMs de cada rede, para pôr na bio e
 * nos anúncios, e o rodízio de quem do time recebe os leads que chegam por ela.
 */
@Component({
  selector: 'app-captura-de-leads',
  imports: [
    DatePipe,
    FormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="grade">
      <section class="cartao" aria-labelledby="t-link">
        <h2 id="t-link">Link para as redes sociais</h2>
        <p class="dica">
          A página pede só nome, WhatsApp e e-mail (opcional). Cada link leva a rede e a campanha, e
          o lead já cai no funil com o canal certo.
        </p>
        <div class="campos">
          <mat-form-field>
            <mat-label>Onde o link vai</mat-label>
            <mat-select [ngModel]="atalho()" (ngModelChange)="atalho.set($event)">
              @for (a of atalhos; track $index) {
                <mat-option [value]="$index">{{ a.rotulo }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Campanha</mat-label>
            <input
              matInput
              [ngModel]="campanha()"
              (ngModelChange)="campanha.set($event)"
              placeholder="Ex.: Clínicas dezembro"
            />
            <mat-hint>Aparece no cartão do lead e no alerta.</mat-hint>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Criativo (opcional)</mat-label>
            <input
              matInput
              [ngModel]="criativo()"
              (ngModelChange)="criativo.set($event)"
              placeholder="Ex.: reels-agenda"
            />
            <mat-hint>Para comparar anúncios da mesma campanha.</mat-hint>
          </mat-form-field>
        </div>
        <div class="link" aria-live="polite">
          <code>{{ link() }}</code>
        </div>
        <div class="acoes">
          <button mat-flat-button type="button" (click)="copiar(link())">Copiar link</button>
          <a mat-stroked-button [href]="link()" target="_blank" rel="noopener">Abrir a página</a>
        </div>
        <p class="dica">
          Link sem campanha, para o site ou o e-mail:
          <button mat-button type="button" class="link-simples" (click)="copiar(paginaSemUtm)">
            {{ paginaSemUtm }}
          </button>
        </p>
      </section>

      <section class="cartao" aria-labelledby="t-rodizio">
        <h2 id="t-rodizio">Rodízio dos leads</h2>
        <p class="dica">
          Cada lead novo vai para quem recebeu há mais tempo. Se ninguém estiver aqui, o lead entra
          sem responsável e o alerta pede para escolher.
        </p>
        @switch (estado()) {
          @case ('carregando') {
            <div class="esqueleto" aria-busy="true" aria-label="Carregando o rodízio"></div>
          }
          @case ('erro') {
            <p class="alerta" role="alert">
              Não foi possível carregar o rodízio.
              <button mat-button type="button" (click)="carregar()">Tentar de novo</button>
            </p>
          }
          @default {
            @if (lista().length === 0) {
              <p class="vazio">Ninguém no rodízio.</p>
            } @else {
              <ol class="pessoas">
                @for (p of lista(); track p.id; let i = $index, primeiro = $first, ultimo = $last) {
                  <li>
                    <div class="quem">
                      <strong>{{ p.nome ?? 'Pessoa do time' }}</strong>
                      @if (p.proximo && !alterado()) {
                        <span class="badge destaque">próximo lead</span>
                      }
                      <span class="quando">
                        @if (p.ultimoLeadEm) {
                          último lead em {{ p.ultimoLeadEm | date: 'dd/MM, HH:mm' }}
                        } @else {
                          ainda não recebeu
                        }
                      </span>
                    </div>
                    @if (podeEditar) {
                      <div class="botoes">
                        <button
                          mat-icon-button
                          type="button"
                          [disabled]="primeiro"
                          (click)="mover(i, -1)"
                          [attr.aria-label]="'Subir ' + p.nome"
                        >
                          ↑
                        </button>
                        <button
                          mat-icon-button
                          type="button"
                          [disabled]="ultimo"
                          (click)="mover(i, 1)"
                          [attr.aria-label]="'Descer ' + p.nome"
                        >
                          ↓
                        </button>
                        <button mat-button type="button" (click)="tirar(i)">Tirar</button>
                      </div>
                    }
                  </li>
                }
              </ol>
            }
            @if (podeEditar) {
              <div class="incluir">
                <mat-form-field>
                  <mat-label>Incluir pessoa do time</mat-label>
                  <mat-select
                    [value]="null"
                    (selectionChange)="incluir($event.value); $event.source.value = null"
                  >
                    @for (p of foraDoRodizio(); track p.id) {
                      <mat-option [value]="p">{{ p.nome }}</mat-option>
                    } @empty {
                      <mat-option disabled>Todo o time já está no rodízio</mat-option>
                    }
                  </mat-select>
                </mat-form-field>
                <button
                  mat-flat-button
                  type="button"
                  [disabled]="!alterado() || salvando()"
                  (click)="salvar()"
                >
                  Salvar rodízio
                </button>
              </div>
            }
          }
        }
      </section>
    </div>
  `,
  styles: `
    .grade {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(340px, 1fr));
      gap: 16px;
      align-items: start;
    }
    h2 {
      margin: 0 0 4px;
    }
    .dica {
      color: var(--ink-2);
      margin: 0 0 16px;
    }
    .campos {
      display: grid;
      gap: 4px;
    }
    .link {
      background: var(--bg-alt);
      border: 1px solid var(--line);
      border-radius: 10px;
      padding: 12px;
      margin: 12px 0;
      overflow-wrap: anywhere;
    }
    .link code {
      font-size: 0.8125rem;
    }
    .acoes {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      margin-bottom: 16px;
    }
    .link-simples {
      font-family: monospace;
      font-size: 0.8125rem;
    }
    .pessoas {
      list-style: none;
      counter-reset: vez;
      margin: 0 0 16px;
      padding: 0;
    }
    .pessoas li {
      counter-increment: vez;
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      padding: 10px 0;
      border-bottom: 1px solid var(--line);
    }
    .pessoas li::before {
      content: counter(vez);
      font-weight: 600;
      color: var(--ink-2);
      width: 20px;
    }
    .quem {
      flex: 1;
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 4px 8px;
    }
    .quando {
      flex-basis: 100%;
      color: var(--ink-2);
      font-size: 0.8125rem;
    }
    .botoes {
      display: flex;
      align-items: center;
    }
    .incluir {
      display: flex;
      flex-wrap: wrap;
      gap: 12px;
      align-items: baseline;
    }
    .incluir mat-form-field {
      flex: 1;
      min-width: 220px;
    }
    .vazio {
      color: var(--ink-2);
    }
  `,
})
export class CapturaDeLeads {
  private readonly api = inject(VendasApi);
  private readonly time = inject(TimeApi);
  private readonly snack = inject(MatSnackBar);
  protected readonly podeEditar = inject(Sessao).pode('vendas:editar');

  protected readonly atalhos = ATALHOS_DE_LINK;
  protected readonly atalho = signal(0);
  protected readonly campanha = signal('');
  protected readonly criativo = signal('');
  private readonly base = enderecoDoSmartCloud(window.location.origin);
  protected readonly paginaSemUtm = new URL(PAGINA_DE_CAPTURA, this.base).toString();
  protected readonly link = computed(() => {
    const a = this.atalhos[this.atalho()];
    return linkDeCaptura(this.base, {
      source: a.source,
      medium: a.medium,
      campaign: this.campanha(),
      content: this.criativo(),
    });
  });

  protected readonly estado = signal<'carregando' | 'erro' | 'pronto'>('carregando');
  protected readonly lista = signal<ParticipanteDoRodizio[]>([]);
  private readonly pessoas = signal<PessoaDoTime[]>([]);
  protected readonly alterado = signal(false);
  protected readonly salvando = signal(false);
  protected readonly foraDoRodizio = computed(() => {
    const dentro = new Set(this.lista().map((p) => p.id));
    return this.pessoas().filter((p) => !dentro.has(p.id));
  });

  constructor() {
    this.carregar();
  }

  carregar(): void {
    this.estado.set('carregando');
    forkJoin([this.api.rodizio(), this.time.pessoas()]).subscribe({
      next: ([r, pessoas]) => {
        this.lista.set(r.participantes);
        this.pessoas.set(pessoas);
        this.alterado.set(false);
        this.estado.set('pronto');
      },
      error: () => this.estado.set('erro'),
    });
  }

  protected async copiar(texto: string): Promise<void> {
    try {
      await navigator.clipboard.writeText(texto);
      this.snack.open('Link copiado.', undefined, { duration: 2500 });
    } catch {
      this.snack.open('Não deu para copiar: selecione o link e copie.', 'OK', { duration: 5000 });
    }
  }

  protected incluir(p: PessoaDoTime | null): void {
    if (!p) return;
    this.lista.update((l) => [...l, { ...p, ultimoLeadEm: null, proximo: false }]);
    this.alterado.set(true);
  }

  protected tirar(i: number): void {
    this.lista.update((l) => l.filter((_, j) => j !== i));
    this.alterado.set(true);
  }

  protected mover(i: number, delta: number): void {
    this.lista.update((l) => {
      const nova = [...l];
      [nova[i], nova[i + delta]] = [nova[i + delta], nova[i]];
      return nova;
    });
    this.alterado.set(true);
  }

  protected salvar(): void {
    this.salvando.set(true);
    this.api.definirRodizio(this.lista()).subscribe({
      next: (r) => {
        this.lista.set(r.participantes);
        this.alterado.set(false);
        this.salvando.set(false);
        this.snack.open('Rodízio salvo.', undefined, { duration: 2500 });
      },
      error: (e) => {
        this.salvando.set(false);
        this.snack.open(mensagemDeErro(e, 'Não foi possível salvar o rodízio.'), 'OK', {
          duration: 6000,
        });
      },
    });
  }
}
