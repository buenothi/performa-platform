import { ChangeDetectionStrategy, Component } from '@angular/core';
import { MatTabsModule } from '@angular/material/tabs';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Icone } from '@performa/shared';

/**
 * Configurações: um lugar só para os ajustes da ferramenta. Cada aba é uma rota filha, então o link de cada uma
 * pode ser compartilhado. Para um ajuste novo, acrescente uma aba aqui e a rota em app.routes.ts.
 */
@Component({
  selector: 'app-modulo-configuracoes',
  imports: [Icone, RouterLink, RouterLinkActive, RouterOutlet, MatTabsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1><pf-icone nome="configuracoes" />Configurações</h1>
    <nav mat-tab-nav-bar mat-stretch-tabs="false" mat-align-tabs="start" [tabPanel]="painel" aria-label="Seções de configurações" class="abas">
      @for (aba of abas; track aba.rota) {
        <a mat-tab-link [routerLink]="aba.rota" routerLinkActive #ativa="routerLinkActive" [active]="ativa.isActive">{{ aba.rotulo }}</a>
      }
    </nav>
    <mat-tab-nav-panel #painel><router-outlet /></mat-tab-nav-panel>
  `,
  styles: `
    h1 { margin-bottom: 8px; }
    .abas { margin-bottom: 20px; background: transparent; }
  `,
})
export class ModuloConfiguracoes {
  protected readonly abas = [
    { rotulo: 'Usuários', rota: '/configuracoes/usuarios' },
    { rotulo: 'Acesso', rota: '/configuracoes/acesso' },
    { rotulo: 'Serviços e preços', rota: '/configuracoes/servicos' },
    { rotulo: 'Integrações', rota: '/configuracoes/integracoes' },
    { rotulo: 'Dados da Performa', rota: '/configuracoes/dados-da-performa' },
  ];
}
