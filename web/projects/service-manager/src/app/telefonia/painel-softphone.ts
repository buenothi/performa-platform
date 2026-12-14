import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, computed, effect, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { Icone, Sessao, formatarTelefone } from '@performa/shared';
import { Softphone } from './softphone';

const TECLAS = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '*', '0', '#'];

/**
 * Telefone flutuante no canto da tela do Service Manager. Fechado, é um botão com a situação do ramal; aberto, é o
 * discador ou a chamada em curso. Abre sozinho quando chega uma chamada e fica por cima de qualquer tela, então dá
 * para navegar (abrir a ficha da empresa) sem derrubar a ligação.
 */
@Component({
  selector: 'app-painel-softphone',
  imports: [FormsModule, Icone, MatButtonModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (visivel()) {
      @if (aberto()) {
        <section class="painel" role="dialog" aria-labelledby="sp-titulo" (keydown.escape)="fechar()">
          <header>
            <span class="ponto" [class]="'ponto ' + tel.estado()" aria-hidden="true"></span>
            <h2 id="sp-titulo">{{ tel.ramal() ? 'Ramal ' + tel.ramal() : 'Telefone' }}</h2>
            <span class="situacao">{{ situacao() }}</span>
            <button mat-icon-button type="button" class="fechar" (click)="fechar()" aria-label="Fechar telefone">
              <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true"><path fill="currentColor" d="M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/></svg>
            </button>
          </header>

          @if (tel.chamada(); as c) {
            <div class="chamada" aria-live="polite">
              <p class="quem">{{ c.nome || tel_(c.numero) }}</p>
              @if (c.nome) { <p class="numero">{{ tel_(c.numero) }}</p> }
              <p class="fase">
                @switch (c.fase) {
                  @case ('tocando') { Chamada recebida… }
                  @case ('chamando') { Chamando… }
                  @case ('em-curso') { {{ c.espera ? 'Em espera' : 'Em chamada' }} · {{ cronometro() }} }
                }
              </p>
              @if (c.fase === 'tocando') {
                <div class="linha-botoes">
                  <button mat-flat-button type="button" class="atender" (click)="tel.atender()">
                    <pf-icone nome="telefone" /> Atender
                  </button>
                  <button mat-flat-button type="button" class="perigo" (click)="tel.desligar()">
                    <pf-icone nome="desligar" /> Recusar
                  </button>
                </div>
              } @else {
                @if (c.fase === 'em-curso') {
                  <div class="linha-botoes controles">
                    <button mat-stroked-button type="button" [class.ligado]="c.mudo" [attr.aria-pressed]="c.mudo" (click)="tel.alternarMudo()">
                      {{ c.mudo ? 'Ativar microfone' : 'Mudo' }}
                    </button>
                    <button mat-stroked-button type="button" [class.ligado]="c.espera" [attr.aria-pressed]="c.espera" (click)="tel.alternarEspera()">
                      {{ c.espera ? 'Retomar' : 'Espera' }}
                    </button>
                    <button mat-stroked-button type="button" [class.ligado]="tecladoNaChamada()" [attr.aria-pressed]="tecladoNaChamada()"
                            (click)="tecladoNaChamada.set(!tecladoNaChamada())">Teclado</button>
                  </div>
                  @if (tecladoNaChamada()) {
                    <div class="teclado" role="group" aria-label="Teclado">
                      @for (t of teclas; track t) { <button type="button" (click)="tel.tecla(t)">{{ t }}</button> }
                    </div>
                  }
                }
                <button mat-flat-button type="button" class="perigo largo" (click)="tel.desligar()">
                  <pf-icone nome="desligar" /> Desligar
                </button>
              }
            </div>
          } @else if (tel.estado() === 'pronto') {
            <form class="discador" (ngSubmit)="ligar()">
              <label class="sr" for="sp-numero">Número ou ramal</label>
              <input #campo id="sp-numero" name="numero" [(ngModel)]="numero" inputmode="tel" autocomplete="off"
                     placeholder="Número ou ramal" (keydown)="soDiscavel($event)" />
              <div class="teclado" role="group" aria-label="Teclado">
                @for (t of teclas; track t) { <button type="button" (click)="digitar(t)">{{ t }}</button> }
              </div>
              <p class="dica">Disque como no telefone do escritório{{ tel.prefixo() ? ': ' + tel.prefixo() + ' + DDD + número para fora' : '' }}.</p>
              <button mat-flat-button type="submit" class="atender largo" [disabled]="!numero.trim()">
                <pf-icone nome="telefone" /> Ligar
              </button>
            </form>
          } @else {
            <div class="aviso">
              @switch (tel.estado()) {
                @case ('carregando') { <p>Buscando o seu ramal…</p> }
                @case ('conectando') { <p>Conectando à central…</p> }
                @case ('indisponivel') {
                  <p>{{ tel.mensagem() || 'A telefonia não está configurada.' }}</p>
                  @if (sessao.pode('configuracoes:editar')) {
                    <a mat-button routerLink="/configuracoes/telefonia" (click)="fechar()">Abrir Configurações &gt; Telefonia</a>
                  }
                }
                @case ('falha') {
                  <p>{{ tel.mensagem() }}</p>
                  <button mat-stroked-button type="button" (click)="tel.iniciar()">Tentar de novo</button>
                }
              }
            </div>
          }
          @if (tel.mensagem() && !tel.chamada() && tel.estado() === 'pronto') {
            <p class="ultimo" role="status">{{ tel.mensagem() }}</p>
          }
        </section>
      }
      <button type="button" class="gatilho" [class.tocando]="tel.chamada()?.fase === 'tocando'" [class.em-chamada]="tel.ocupado()"
              (click)="aberto() ? fechar() : abrir()" [attr.aria-expanded]="aberto()"
              [attr.aria-label]="'Telefone: ' + situacao()">
        <pf-icone nome="telefone" />
        <span class="ponto" [class]="'ponto ' + tel.estado()" aria-hidden="true"></span>
      </button>
    }
  `,
  styles: `
    :host { position: fixed; right: 24px; bottom: 24px; z-index: 900; display: flex; flex-direction: column; align-items: flex-end; gap: 12px; }
    .gatilho {
      position: relative; width: 56px; height: 56px; border-radius: 50%; border: 0; cursor: pointer;
      background: var(--ink); color: #fff; display: grid; place-items: center; box-shadow: 0 6px 18px rgba(0,0,0,.18);
      --pf-icone: 26px;
    }
    .gatilho:focus-visible { outline: 3px solid var(--brand-dark); outline-offset: 3px; }
    .gatilho.em-chamada { background: #1e7d4f; }
    .gatilho.tocando { background: #1e7d4f; animation: pulso 1s infinite; }
    @keyframes pulso { 50% { box-shadow: 0 0 0 10px rgba(30,125,79,.25); } }
    @media (prefers-reduced-motion: reduce) { .gatilho.tocando { animation: none; } }
    .gatilho .ponto { position: absolute; right: 6px; top: 6px; border: 2px solid var(--ink); }
    .ponto { width: 10px; height: 10px; border-radius: 50%; background: #9aa0a6; flex: none; }
    .ponto.pronto { background: #2fbf71; }
    .ponto.conectando, .ponto.carregando { background: #f2b233; }
    .ponto.falha { background: var(--perigo); }
    .painel {
      width: 300px; max-width: calc(100vw - 32px); background: #fff; border: 1px solid var(--line); border-radius: 16px;
      box-shadow: 0 12px 32px rgba(0,0,0,.16); padding: 12px 16px 16px;
    }
    header { display: flex; align-items: center; gap: 8px; margin-bottom: 8px; }
    h2 { font-size: .95rem; margin: 0; }
    .situacao { color: var(--ink-2); font-size: .8125rem; }
    .fechar { margin-left: auto; }
    .discador { display: flex; flex-direction: column; gap: 10px; }
    input {
      font: inherit; font-size: 1.25rem; text-align: center; letter-spacing: .04em; padding: 10px; border-radius: 10px;
      border: 1px solid var(--line); width: 100%; box-sizing: border-box;
    }
    input:focus { outline: 2px solid var(--brand-dark); border-color: transparent; }
    .teclado { display: grid; grid-template-columns: repeat(3, 1fr); gap: 6px; }
    .teclado button {
      font: inherit; font-size: 1.1rem; padding: 10px 0; border-radius: 10px; border: 1px solid var(--line);
      background: var(--bg-alt); cursor: pointer;
    }
    .teclado button:hover { background: var(--brand-claro); }
    .dica { margin: 0; font-size: .75rem; color: var(--ink-2); }
    .largo { width: 100%; }
    .atender { background: #1e7d4f !important; color: #fff !important; }
    .perigo { background: var(--perigo) !important; color: #fff !important; }
    .atender pf-icone, .perigo pf-icone { --pf-icone: 20px; margin-right: 6px; vertical-align: middle; }
    .chamada { display: flex; flex-direction: column; gap: 6px; text-align: center; }
    .quem { font-size: 1.15rem; font-weight: 600; margin: 4px 0 0; overflow-wrap: anywhere; }
    .numero, .fase { margin: 0; color: var(--ink-2); }
    .fase { font-variant-numeric: tabular-nums; margin-bottom: 6px; }
    .linha-botoes { display: flex; gap: 8px; }
    .linha-botoes > * { flex: 1; }
    .controles button { padding: 0 6px; font-size: .8125rem; }
    .controles .ligado { background: var(--brand-claro); border-color: var(--brand-dark); }
    .aviso p { margin: 4px 0 8px; color: var(--ink-2); }
    .ultimo { margin: 10px 0 0; font-size: .8125rem; color: var(--ink-2); text-align: center; }
    .sr { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
    @media (max-width: 599.98px) { :host { right: 16px; bottom: 16px; } }
  `,
})
export class PainelSoftphone {
  protected readonly tel = inject(Softphone);
  protected readonly sessao = inject(Sessao);
  protected readonly teclas = TECLAS;
  protected readonly aberto = signal(false);
  protected readonly tecladoNaChamada = signal(false);
  protected readonly agora = signal(Date.now());
  protected numero = '';
  private readonly campo = viewChild<ElementRef<HTMLInputElement>>('campo');

  /** Só aparece para quem pode usar o telefone, e some para quem não tem ramal (exceto o administrador, que configura). */
  protected readonly visivel = computed(
    () => this.sessao.pode('telefonia:usar') && (this.tel.estado() !== 'indisponivel' || this.sessao.pode('configuracoes:editar')),
  );

  protected readonly situacao = computed(() => {
    const c = this.tel.chamada();
    if (c?.fase === 'tocando') return 'chamada recebida';
    if (c) return 'em chamada';
    return { carregando: 'carregando', indisponivel: 'sem ramal', conectando: 'conectando', pronto: 'disponível', falha: 'com problema' }[
      this.tel.estado()
    ];
  });

  protected readonly cronometro = computed(() => {
    const inicio = this.tel.chamada()?.inicio;
    if (!inicio) return '00:00';
    const s = Math.max(0, Math.floor((this.agora() - inicio) / 1000));
    const mm = String(Math.floor(s / 60)).padStart(2, '0');
    const ss = String(s % 60).padStart(2, '0');
    return s >= 3600 ? `${Math.floor(s / 3600)}:${mm.slice(-2)}:${ss}` : `${mm}:${ss}`;
  });

  protected readonly tel_ = (n: string) => (/^\d{10,11}$/.test(n) ? formatarTelefone(n) : n);

  constructor() {
    this.tel.iniciar();
    // Chegou ou saiu uma chamada: abre o painel.
    effect(() => {
      if (this.tel.chamou() > 0) this.aberto.set(true);
    });
    effect(() => {
      if (!this.tel.chamada()) this.tecladoNaChamada.set(false);
    });
    const relogio = setInterval(() => this.tel.chamada()?.inicio && this.agora.set(Date.now()), 1000);
    inject(DestroyRef).onDestroy(() => clearInterval(relogio));
  }

  protected abrir(): void {
    this.aberto.set(true);
    if (typeof Notification !== 'undefined' && Notification.permission === 'default') {
      // Para avisar de chamada com a aba escondida. Pedido num clique, como os navegadores exigem.
      void Notification.requestPermission();
    }
    setTimeout(() => this.campo()?.nativeElement.focus());
  }

  protected fechar(): void {
    this.aberto.set(false);
  }

  protected digitar(t: string): void {
    this.numero += t;
    this.campo()?.nativeElement.focus();
  }

  protected soDiscavel(e: KeyboardEvent): void {
    if (e.key.length === 1 && !/[0-9*#+]/.test(e.key) && !e.ctrlKey && !e.metaKey) e.preventDefault();
  }

  protected ligar(): void {
    const n = this.numero.replace(/[^0-9*#+]/g, '');
    if (!n) return;
    // Digitado à mão vai como está, igual a um ramal de mesa; o prefixo automático é só para o Ligar dos contatos.
    this.tel.ligar(n, null, false);
    this.numero = '';
  }
}
