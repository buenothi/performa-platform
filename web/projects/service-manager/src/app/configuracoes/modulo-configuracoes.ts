import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Icone, TopoFixo } from '@performa/shared';

/**
 * Configurações: um lugar só para os ajustes da ferramenta. Cada seção é uma rota filha, então o link de cada uma
 * pode ser compartilhado. Com mais de cinco seções as abas não cabiam numa linha, então a navegação é um menu
 * vertical à esquerda (no celular, uma faixa que rola para o lado). Para um ajuste novo, acrescente uma seção aqui
 * e a rota em app.routes.ts.
 */
@Component({
  selector: 'app-modulo-configuracoes',
  imports: [TopoFixo, Icone, RouterLink, RouterLinkActive, RouterOutlet],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div pfTopoFixo><h1><pf-icone nome="configuracoes" />Configurações</h1></div>
    <div class="grade">
      <nav class="secoes" aria-label="Seções de configurações">
        @for (s of secoes; track s.rota) {
          <a #link [routerLink]="s.rota" routerLinkActive="ativa" ariaCurrentWhenActive="page"
             (isActiveChange)="$event && mostrar(link)">
            <span class="rotulo">{{ s.rotulo }}</span>
            <span class="desc">{{ s.descricao }}</span>
          </a>
        }
      </nav>
      <div class="conteudo"><router-outlet /></div>
    </div>
  `,
  styles: `
    h1 { margin-bottom: 16px; }
    .grade { display: grid; grid-template-columns: 240px minmax(0, 1fr); gap: 24px; align-items: start; }
    .secoes { display: flex; flex-direction: column; gap: 2px; position: sticky; top: calc(var(--pf-abaixo-do-topo) + 16px); }
    .secoes a {
      display: block; padding: 10px 14px; border-radius: 10px; color: var(--ink); text-decoration: none;
      border-left: 3px solid transparent;
    }
    .secoes a:hover { background: #fff; }
    .secoes a.ativa { background: var(--brand-claro); border-left-color: var(--brand-dark); }
    .secoes a.ativa .rotulo { color: var(--brand-dark); font-weight: 600; }
    .rotulo { display: block; font-size: .9375rem; }
    .desc { display: block; margin-top: 2px; font-size: .8125rem; color: var(--ink-2); }
    /* Abaixo de 900 px o menu vira uma faixa horizontal acima do conteúdo, sem as descrições. */
    @media (max-width: 900px) {
      .grade { grid-template-columns: minmax(0, 1fr); gap: 16px; }
      .secoes { position: static; flex-direction: row; overflow-x: auto; gap: 6px; padding-bottom: 4px; }
      .secoes a { flex: none; padding: 8px 14px; border-left: 0; border: 1px solid var(--line); border-radius: 999px; background: #fff; }
      .secoes a.ativa { border-color: var(--brand-dark); }
      .desc { display: none; }
    }
  `,
})
export class ModuloConfiguracoes {
  protected readonly secoes = [
    { rotulo: 'Usuários', descricao: 'Time Performa e convites', rota: '/configuracoes/usuarios' },
    { rotulo: 'Acesso', descricao: 'Validade do convite e domínios', rota: '/configuracoes/acesso' },
    { rotulo: 'Serviços e preços', descricao: 'Catálogo usado nos contratos', rota: '/configuracoes/servicos' },
    { rotulo: 'Integrações', descricao: 'Asaas, Clicksign, WhatsApp, Slack e nuvens', rota: '/configuracoes/integracoes' },
    { rotulo: 'Alertas', descricao: 'Avisos do time por WhatsApp, Slack e Teams', rota: '/configuracoes/alertas' },
    { rotulo: 'Armazenamento', descricao: 'Onde ficam contratos e anexos', rota: '/configuracoes/armazenamento' },
    { rotulo: 'Telefonia', descricao: 'Central em nuvem e ramais do time', rota: '/configuracoes/telefonia' },
    { rotulo: 'Dados da Performa', descricao: 'Quem aparece como contratada', rota: '/configuracoes/dados-da-performa' },
  ];

  /** No celular a faixa rola para o lado: traz a seção aberta para a vista. */
  protected mostrar(link: HTMLElement): void {
    setTimeout(() => link.scrollIntoView({ block: 'nearest', inline: 'nearest' }));
  }
}
