import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ItemMenu, Shell, ehPaginaPublica } from '@performa/shared';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Shell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (publica) {
      <router-outlet />
    } @else {
      <pf-shell produto="Smart Cloud" descricao="Portal do cliente" layout="topo" [menu]="menu"
        ><router-outlet
      /></pf-shell>
    }
  `,
})
export class App {
  /** A página de captura abre sem login e sem a moldura do portal. */
  protected readonly publica = ehPaginaPublica(window.location.pathname);
  protected readonly menu: ItemMenu[] = [
    { rotulo: 'Início', rota: '/', icone: 'inicio' },
    { rotulo: 'Minha empresa', rota: '/empresa', icone: 'empresa' },
    { rotulo: 'Contatos', rota: '/contatos', icone: 'contatos' },
    { rotulo: 'Contratos', rota: '/contratos', icone: 'contratos' },
    { rotulo: 'Faturas', rota: '/faturas', icone: 'financeiro' },
  ];
}
