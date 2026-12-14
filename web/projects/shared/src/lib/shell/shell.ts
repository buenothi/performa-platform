import { BreakpointObserver } from '@angular/cdk/layout';
import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, computed, effect, inject, input, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatListModule } from '@angular/material/list';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { map } from 'rxjs';
import { Icone, NomeDoIcone } from '../icone/icone';
import { ROTULO_PAPEL_TIME } from '../configuracoes';
import { Sessao } from '../sessao';

const ROTULO_PAPEL: Record<string, string> = {
  ...ROTULO_PAPEL_TIME,
  CLIENTE_ADMIN: 'Administrador da empresa',
  CLIENTE_FINANCEIRO: 'Financeiro',
  CLIENTE_LEITOR: 'Consulta',
};

export interface ItemMenu {
  rotulo: string;
  rota: string;
  /** Ícone que ilustra o módulo, ao lado do rótulo. */
  icone?: NomeDoIcone;
}

/**
 * Moldura comum às duas faces. {@code lateral}: menu à esquerda, para o Service Manager (desktop-first).
 * {@code topo}: barra simples no topo, para o Smart Cloud (mobile-first).
 */
@Component({
  selector: 'pf-shell',
  imports: [NgTemplateOutlet, Icone, RouterLink, RouterLinkActive, MatButtonModule, MatListModule, MatMenuModule, MatSidenavModule, MatToolbarModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <a class="pular" href="#conteudo">Pular para o conteúdo</a>
    @if (layout() === 'lateral') {
      <mat-sidenav-container class="moldura">
        <!-- Preso à janela: a lateral tem a altura da tela e não cresce com a página, então a conta fica no rodapé
             dela; só com módulos demais a lista rola e empurra a conta para baixo. -->
        <mat-sidenav #lateral [mode]="largo() ? 'side' : 'over'" [opened]="largo()" [fixedInViewport]="true" class="lateral">
          <ng-container *ngTemplateOutlet="marca; context: { lateral: true }" />
          <nav aria-label="Principal">
            <mat-nav-list>
              @for (item of menu(); track item.rota) {
                <!-- O destaque vem direto do RouterLinkActive (classe do MDC), não de [activated]: com OnPush
                     o binding não era reavaliado ao trocar de módulo e o item anterior ficava aceso. -->
                <a mat-list-item [routerLink]="item.rota" routerLinkActive="mdc-list-item--activated"
                   [routerLinkActiveOptions]="item.rota === '/' ? soOInicio : { exact: false }" ariaCurrentWhenActive="page"
                   (click)="largo() || lateral.close()">
                  @if (item.icone) { <pf-icone matListItemIcon [nome]="item.icone" /> }
                  <span matListItemTitle>{{ item.rotulo }}</span>
                </a>
              }
            </mat-nav-list>
          </nav>
          <ng-container *ngTemplateOutlet="conta; context: { completo: true }" />
        </mat-sidenav>
        <mat-sidenav-content>
          @if (!largo()) {
            <mat-toolbar #barra class="barra">
              <button mat-icon-button type="button" (click)="lateral.toggle()" aria-label="Abrir menu">
                <svg viewBox="0 0 24 24" width="24" height="24" aria-hidden="true"><path fill="currentColor" d="M3 6h18v2H3zm0 5h18v2H3zm0 5h18v2H3z"/></svg>
              </button>
              <ng-container *ngTemplateOutlet="marca; context: { lateral: false }" />
            </mat-toolbar>
          }
          <main id="conteudo" tabindex="-1"><ng-container *ngTemplateOutlet="conteudo" /></main>
        </mat-sidenav-content>
      </mat-sidenav-container>
    } @else {
      <mat-toolbar class="barra topo"><div class="faixa">
        <ng-container *ngTemplateOutlet="marca; context: { lateral: false }" />
        <nav aria-label="Principal">
          @for (item of menu(); track item.rota) {
            <a mat-button [routerLink]="item.rota" routerLinkActive="ativo" ariaCurrentWhenActive="page"
               [routerLinkActiveOptions]="item.rota === '/' ? soOInicio : { exact: false }">
              @if (item.icone) { <pf-icone matButtonIcon [nome]="item.icone" /> }
              {{ item.rotulo }}
            </a>
          }
        </nav>
        <ng-container *ngTemplateOutlet="conta; context: { completo: false }" />
      </div></mat-toolbar>
      <main id="conteudo" tabindex="-1" class="estreito"><ng-container *ngTemplateOutlet="conteudo" /></main>
    }
    <ng-template #conteudo><ng-content /></ng-template>

    <!-- Marca: o logo é da empresa (Performa) e, separado dele por um filete, o nome do aplicativo com um selo
         de sigla, como um ícone de app. Assim fica claro o que é marca e o que é produto. -->
    <ng-template #marca let-lateral="lateral">
      <a class="marca" [class.marca-lateral]="lateral" routerLink="/" [attr.aria-label]="'Performa ' + produto() + ', início'">
        <img class="logo" src="logo-performa.png" alt="" width="402" height="134" />
        <span class="filete" aria-hidden="true"></span>
        <span class="app">
          <span class="selo" aria-hidden="true">{{ sigla() }}</span>
          <span class="app-texto">
            <span class="app-nome">{{ produto() }}</span>
            @if (descricao()) { <span class="app-desc">{{ descricao() }}</span> }
          </span>
        </span>
      </a>
    </ng-template>

    <!-- Conta: quem está logado e com que papel; Sair fica no menu da conta, não como botão sempre à vista. -->
    <ng-template #conta let-completo="completo">
      <button type="button" class="conta" [class.completa]="completo" [matMenuTriggerFor]="menuConta"
              [attr.aria-label]="'Conta de ' + (nome() || 'usuário') + ', abrir menu'">
        <span class="iniciais" aria-hidden="true">{{ iniciais() }}</span>
        <span class="quem">
          <span class="nome">{{ completo ? nome() : primeiroNome() }}</span>
          @if (completo && papel()) { <span class="papel">{{ papel() }}</span> }
        </span>
      </button>
      <mat-menu #menuConta="matMenu" [yPosition]="completo ? 'above' : 'below'">
        @if (sessao.me()?.email; as email) { <p class="email" (click)="$event.stopPropagation()">{{ email }}</p> }
        <button mat-menu-item type="button" (click)="sessao.sair()">Sair</button>
      </mat-menu>
    </ng-template>
  `,
  styles: `
    :host { display: block; min-height: 100vh; background: var(--bg-alt); }
    .pular { position: absolute; left: -999px; }
    .pular:focus { left: 16px; top: 8px; background: #fff; padding: 8px 12px; border-radius: 8px; z-index: 10; }
    /* Quem rola é a janela, não a moldura: o overflow do Material (hidden/auto) faria o position: sticky do
       topo das telas e da barra do celular não grudar. clip corta sem virar área de rolagem. */
    .moldura { min-height: 100vh; background: var(--bg-alt); overflow: clip; }
    .moldura > ::ng-deep .mat-drawer-content { overflow: visible; }
    .lateral { width: 232px; border-right: 1px solid var(--line); background: #fff; display: flex; overflow: hidden; }
    /* A lista ocupa o espaço que sobra e empurra a conta para o rodapé; se não couber, a lateral inteira rola. */
    /* Sem recuo na lateral nem margens negativas: nada passa da largura, então não aparece barra de rolagem (no Windows,
       a barra horizontal roubava altura e puxava a vertical). Só rola, na vertical, quando os módulos não cabem. */
    .lateral ::ng-deep .mat-drawer-inner-container { display: flex; flex-direction: column; overflow: hidden auto; overscroll-behavior: contain; scrollbar-width: thin; }
    .lateral nav { flex: 1 0 auto; padding: 0 8px; }
    .lateral .conta { flex: none; }
    /* Ícones do menu: cinza no repouso, cor da marca no item ativo. */
    .lateral pf-icone { color: var(--ink-2); --pf-icone: 24px; }
    .lateral .mdc-list-item--activated pf-icone { color: var(--brand-dark); }
    .topo nav pf-icone { --pf-icone: 20px; margin-right: 6px; color: var(--ink-2); }
    .topo nav a.ativo pf-icone { color: var(--brand-dark); }
    /* Marca: logo da empresa | nome do app com selo. Na lateral, empilhado num bloco próprio. */
    .marca { display: flex; align-items: center; gap: 12px; color: var(--ink); text-decoration: none; border-radius: 10px; min-width: 0; }
    .logo { display: block; height: 36px; width: auto; flex: none; }
    .filete { flex: none; align-self: stretch; width: 1px; margin: 4px 0; background: var(--line); }
    .app { display: flex; align-items: center; gap: 10px; min-width: 0; }
    .selo {
      flex: none; display: grid; place-items: center; width: 32px; height: 32px; border-radius: 9px;
      background: var(--ink); color: #fff; font-size: .75rem; font-weight: 700; letter-spacing: .04em;
    }
    .app-texto { display: flex; flex-direction: column; min-width: 0; line-height: 1.2; }
    .app-nome { font-size: 1rem; font-weight: 700; letter-spacing: -.01em; white-space: nowrap; }
    .app-desc { font-size: .75rem; color: var(--ink-2); white-space: nowrap; }
    .marca-lateral {
      flex-direction: column; align-items: flex-start; gap: 12px; margin: 0 0 16px; padding: 20px 20px 16px;
      border-bottom: 1px solid var(--line); border-radius: 0;
    }
    .marca-lateral .logo { height: auto; width: 100%; max-width: 168px; }
    .marca-lateral .filete { display: none; }
    /* Sem quadro: o nome do app fica logo abaixo do logo, alinhado à esquerda e mais leve que ele. */
    .marca-lateral .app { gap: 8px; padding-left: 2px; }
    .marca-lateral .selo { width: 26px; height: 26px; border-radius: 7px; font-size: .6875rem; }
    .marca-lateral .app-nome { font-size: .9375rem; }
    .marca:hover .app-nome { color: var(--brand-dark); }
    .barra .marca { margin: 0 8px; }
    .topo .marca { flex: none; margin: 0 16px 0 0; }
    .conta {
      display: flex; align-items: center; gap: 10px; min-height: 44px; padding: 4px 12px 4px 4px; border: 1px solid var(--line);
      border-radius: 999px; background: #fff; color: var(--ink); font: 500 .875rem/1.3 var(--font); cursor: pointer; text-align: left; max-width: 100%;
    }
    .conta:hover { background: var(--bg-alt); }
    .conta.completa { margin: 16px 12px; padding: 8px; border-radius: 12px; }
    .iniciais {
      flex: none; display: grid; place-items: center; width: 36px; height: 36px; border-radius: 50%;
      background: var(--brand-claro); color: var(--brand-dark); font-weight: 700; font-size: .875rem;
    }
    .quem { display: flex; flex-direction: column; min-width: 0; }
    .quem .nome { font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .papel { font-size: .8125rem; color: var(--ink-2); }
    .email { margin: 0; padding: 8px 16px; color: var(--ink-2); font-size: .8125rem; border-bottom: 1px solid var(--line); }
    .barra { position: sticky; top: 0; z-index: 2; background: #fff; border-bottom: 1px solid var(--line); }
    .topo { height: auto; min-height: 64px; }
    /* Faixa do topo do Smart Cloud na mesma largura do conteúdo: logo, menu e conta alinhados ao texto. */
    .faixa { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; width: 100%; max-width: 960px; margin: 0 auto; }
    .topo nav { flex: 1; display: flex; gap: 4px; overflow-x: auto; }
    @media (max-width: 640px) {
      .topo { padding-top: 8px; padding-bottom: 4px; }
      .topo .quem { display: none; }
      .topo .conta { padding: 3px; }
      .logo { height: 30px; }
      .app-desc { display: none; }
      .selo { width: 28px; height: 28px; font-size: .6875rem; }
      .topo nav { order: 3; flex-basis: 100%; }
      .topo .marca { flex: 1; gap: 10px; }
      /* No celular, ícone em cima e rótulo embaixo: os quatro itens cabem sem rolar. */
      .topo nav a { flex: 1 1 0; min-width: 0; height: auto; min-height: 56px; padding: 6px 4px; font-size: .8125rem; line-height: 1.2; }
      .topo nav a ::ng-deep .mdc-button__label { white-space: normal; text-align: center; }
      .topo nav a { flex-direction: column; border-radius: 12px; }
      .topo nav pf-icone { margin: 0 0 2px; --pf-icone: 22px; }
    }
    .topo nav a.ativo { background: var(--bg-alt); }
    /* Smart Cloud: alvos de toque de 44 px no menu e no Sair. */
    .topo nav a { min-height: 44px; }
    main { --pf-respiro: 24px; max-width: 1200px; margin: 0 auto; padding: var(--pf-respiro); }
    main.estreito { --pf-respiro: 16px; max-width: 992px; }
    main:focus { outline: none; }
  `,
  host: { '[attr.data-layout]': 'layout()' },
})
export class Shell {
  /** Início acende só na raiz, mas com qualquer aba na URL (?aba=numeros). */
  protected readonly soOInicio = { paths: 'exact', queryParams: 'ignored', matrixParams: 'ignored', fragment: 'ignored' } as const;
  readonly produto = input.required<string>();
  /** Uma linha sob o nome do app, dizendo para quem ele é (ex.: "Área do time Performa"). */
  readonly descricao = input<string>('');
  /** Sigla do selo do app: iniciais do nome ("Service Manager" vira SM). */
  protected readonly sigla = computed(() =>
    this.produto().split(/\s+/).filter(Boolean).map((p) => p[0]).join('').slice(0, 2).toUpperCase(),
  );
  readonly menu = input<ItemMenu[]>([]);
  readonly layout = input<'lateral' | 'topo'>('lateral');
  protected readonly sessao = inject(Sessao);
  private readonly telaLarga = toSignal(
    inject(BreakpointObserver)
      .observe('(min-width: 960px)')
      .pipe(map((r) => r.matches)),
    { initialValue: true },
  );
  protected readonly largo = computed(() => this.telaLarga());
  /** Barra do celular (só sem a lateral fixa): sua altura vai em --pf-barra, para o topo das telas grudar abaixo dela. */
  private readonly barra = viewChild('barra', { read: ElementRef });

  constructor() {
    effect((onCleanup) => {
      const raiz = document.documentElement;
      const el = this.barra()?.nativeElement as HTMLElement | undefined;
      if (!el) {
        raiz.style.removeProperty('--pf-barra');
        return;
      }
      const observador = new ResizeObserver(() => raiz.style.setProperty('--pf-barra', `${Math.ceil(el.getBoundingClientRect().height)}px`));
      observador.observe(el);
      onCleanup(() => {
        observador.disconnect();
        raiz.style.removeProperty('--pf-barra');
      });
    });
  }
  protected readonly nome = computed(() => this.sessao.me()?.nome?.trim() || this.sessao.me()?.email || '');
  protected readonly primeiroNome = computed(() => this.nome().split(/\s+/)[0] ?? '');
  protected readonly iniciais = computed(() => {
    const partes = this.nome().split(/[\s@.]+/).filter(Boolean);
    const letras = partes.length > 1 ? partes[0][0] + partes[partes.length - 1][0] : (partes[0] ?? '?').slice(0, 2);
    return letras.toUpperCase();
  });
  /** Papel principal, em português; o administrador aparece primeiro. */
  protected readonly papel = computed(() => {
    const papeis = this.sessao.me()?.papeis ?? [];
    const principal = papeis.includes('PERFORMA_ADMIN') ? 'PERFORMA_ADMIN' : papeis[0];
    return principal ? (ROTULO_PAPEL[principal] ?? principal) : '';
  });
}
