import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ItemMenu, Shell } from '@performa/shared';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Shell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<pf-shell produto="Smart Cloud" layout="topo" [menu]="menu"><router-outlet /></pf-shell>`,
})
export class App {
  protected readonly menu: ItemMenu[] = [
    { rotulo: 'Início', rota: '/' },
    { rotulo: 'Minha empresa', rota: '/empresa' },
    { rotulo: 'Contatos', rota: '/contatos' },
    { rotulo: 'Contratos', rota: '/contratos' },
  ];
}
