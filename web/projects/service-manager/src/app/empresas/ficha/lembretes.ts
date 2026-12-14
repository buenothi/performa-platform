import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import {
  CanalDeAlerta,
  CanalDisponivel,
  Lembrete,
  NotificacoesApi,
  STATUS_DO_LEMBRETE,
  mensagemDeErro,
  normalizarWhatsapp,
} from '@performa/shared';

/** Último canal e número usados, para não digitar de novo a cada lembrete (fica só neste navegador). */
const CHAVE_DESTINO = 'pf-lembrete-destino';

/** Aba Lembretes da ficha: "me lembre disso em tal dia" pelo WhatsApp, Slack ou Teams. */
@Component({
  selector: 'app-lembretes-da-empresa',
  imports: [DatePipe, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form class="cartao novo" (ngSubmit)="criar()" novalidate aria-labelledby="t-novo-lembrete">
      <h2 id="t-novo-lembrete">Novo lembrete</h2>
      @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
      <mat-form-field class="largo">
        <mat-label>Do que lembrar</mat-label>
        <textarea matInput name="texto" [(ngModel)]="texto" rows="2" maxlength="1000"
                  placeholder="Ex.: ligar para o financeiro e confirmar o boleto da implantação"></textarea>
      </mat-form-field>
      <div class="linha">
        <mat-form-field>
          <mat-label>Dia</mat-label>
          <input matInput type="date" name="dia" [(ngModel)]="dia" [min]="hoje" />
        </mat-form-field>
        <mat-form-field>
          <mat-label>Hora</mat-label>
          <input matInput type="time" name="hora" [(ngModel)]="hora" />
        </mat-form-field>
        <mat-form-field>
          <mat-label>Receber por</mat-label>
          <mat-select name="canal" [(ngModel)]="canal">
            @for (c of canais(); track c.canal) {
              <mat-option [value]="c.canal" [disabled]="!c.integracaoAtiva">{{ c.nome }}{{ c.integracaoAtiva ? '' : ' (desligado)' }}</mat-option>
            }
          </mat-select>
          @if (canais().length && !algumLigado()) { <mat-hint>Nenhum canal ligado. Peça ao administrador para ligar em Configurações.</mat-hint> }
        </mat-form-field>
        @if (exigeNumero()) {
          <mat-form-field>
            <mat-label>Seu WhatsApp</mat-label>
            <input matInput name="para" [(ngModel)]="para" placeholder="55 11 98765-4321" inputmode="tel" />
          </mat-form-field>
        }
      </div>
      <div class="rodape">
        <button mat-flat-button type="submit" [disabled]="salvando() || !algumLigado()">Agendar</button>
      </div>
    </form>

    @if (lembretes(); as lista) {
      @if (lista.length) {
        <ul class="lista" aria-label="Lembretes da empresa">
          @for (l of lista; track l.id) {
            <li [class.passado]="l.status !== 'AGENDADO'">
              <div class="quando">
                <time [attr.datetime]="l.quando">{{ l.quando | date: "dd/MM/yyyy 'às' HH:mm" }}</time>
                <span [class]="'badge ' + (l.status === 'AGENDADO' ? 'destaque' : l.status === 'DISPARADO' ? 'ok' : '')">{{ status[l.status] }}</span>
              </div>
              <p class="texto">{{ l.texto }}</p>
              <p class="mudo">{{ l.destino.descricao }}@if (l.criadoPorNome) { · por {{ l.criadoPorNome }} }</p>
              @if (l.status === 'AGENDADO') {
                <button mat-button type="button" (click)="cancelar(l)">Cancelar</button>
              }
            </li>
          }
        </ul>
      } @else {
        <p class="vazio">Nenhum lembrete para esta empresa.</p>
      }
    } @else {
      <div class="esqueleto" aria-busy="true" aria-label="Carregando lembretes"></div>
    }
  `,
  styles: `
    .novo { padding: 16px 20px; max-width: 880px; margin-bottom: 16px; }
    .novo h2 { margin: 0 0 8px; }
    .largo { width: 100%; }
    .linha { display: flex; flex-wrap: wrap; gap: 0 12px; }
    .linha mat-form-field { width: 200px; }
    .rodape { display: flex; justify-content: flex-end; }
    .lista { list-style: none; padding: 0; margin: 0; display: grid; gap: 8px; max-width: 880px; }
    .lista li { background: #fff; border: 1px solid var(--line); border-radius: 12px; padding: 12px 16px; }
    .lista li.passado { background: var(--bg-alt); }
    .quando { display: flex; align-items: center; gap: 8px; font-weight: 600; }
    .texto { margin: 6px 0 2px; white-space: pre-line; }
    .mudo { color: var(--ink-2); margin: 0; font-size: .8125rem; }
    .vazio { color: var(--ink-2); }
  `,
})
export class LembretesDaEmpresa implements OnInit {
  readonly empresaId = input.required<string>();
  private readonly api = inject(NotificacoesApi);
  private readonly aviso = inject(MatSnackBar);
  protected readonly canais = signal<CanalDisponivel[]>([]);
  protected readonly lembretes = signal<Lembrete[] | null>(null);
  protected readonly erro = signal<string | null>(null);
  protected readonly salvando = signal(false);
  protected readonly algumLigado = computed(() => this.canais().some((c) => c.integracaoAtiva));
  protected readonly status = STATUS_DO_LEMBRETE;
  protected readonly hoje = dataLocal(new Date());
  protected texto = '';
  protected dia = dataLocal(new Date(Date.now() + 86_400_000));
  protected hora = '09:00';
  protected canal: CanalDeAlerta | null = null;
  protected para = '';

  ngOnInit(): void {
    const salvo = lerDestino();
    this.para = salvo?.para ?? '';
    this.api.canais().subscribe({
      next: (c) => {
        this.canais.set(c);
        const preferido = c.find((x) => x.canal === salvo?.canal && x.integracaoAtiva) ?? c.find((x) => x.integracaoAtiva);
        this.canal = preferido?.canal ?? null;
      },
      error: () => this.canais.set([]),
    });
    this.api.lembretes(this.empresaId()).subscribe({ next: (l) => this.lembretes.set(l), error: () => this.lembretes.set([]) });
  }

  protected exigeNumero(): boolean {
    return this.canais().find((c) => c.canal === this.canal)?.exigeDestinatario ?? false;
  }

  protected criar(): void {
    if (!this.texto.trim()) return this.erro.set('Escreva do que é o lembrete.');
    if (!this.dia || !this.hora) return this.erro.set('Escolha o dia e a hora.');
    if (!this.canal) return this.erro.set('Escolha por onde receber.');
    const quando = new Date(`${this.dia}T${this.hora}`);
    if (quando.getTime() <= Date.now()) return this.erro.set('Escolha um dia e hora no futuro.');
    const para = this.exigeNumero() ? normalizarWhatsapp(this.para) : '';
    this.erro.set(null);
    this.salvando.set(true);
    this.api.criarLembrete({ empresaId: this.empresaId(), texto: this.texto.trim(), quando: quando.toISOString(), canal: this.canal, para })
      .subscribe({
        next: (l) => {
          this.salvando.set(false);
          gravarDestino(this.canal!, para);
          this.texto = '';
          this.lembretes.update((lista) => [...(lista ?? []), l].sort(ordem));
          this.aviso.open('Lembrete agendado.');
        },
        error: (e) => {
          this.salvando.set(false);
          this.erro.set(mensagemDeErro(e, 'Não foi possível agendar. Tente de novo.'));
        },
      });
  }

  protected cancelar(l: Lembrete): void {
    this.api.cancelarLembrete(l.id).subscribe({
      next: (n) => {
        this.lembretes.update((lista) => lista?.map((x) => (x.id === n.id ? n : x)) ?? null);
        this.aviso.open('Lembrete cancelado.');
      },
      error: (e) => this.aviso.open(mensagemDeErro(e, 'Não foi possível cancelar.')),
    });
  }
}

/** Agendados primeiro, pelo mais próximo; depois os passados. Igual à ordem da API. */
function ordem(a: Lembrete, b: Lembrete): number {
  const ag = (l: Lembrete) => (l.status === 'AGENDADO' ? 0 : 1);
  return ag(a) - ag(b) || a.quando.localeCompare(b.quando);
}

function dataLocal(d: Date): string {
  const z = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${z(d.getMonth() + 1)}-${z(d.getDate())}`;
}

function lerDestino(): { canal: CanalDeAlerta; para: string } | null {
  try {
    return JSON.parse(localStorage.getItem(CHAVE_DESTINO) ?? 'null');
  } catch {
    return null;
  }
}

function gravarDestino(canal: CanalDeAlerta, para: string): void {
  try {
    localStorage.setItem(CHAVE_DESTINO, JSON.stringify({ canal, para }));
  } catch {
    // Navegador sem armazenamento: só não lembra o destino.
  }
}
