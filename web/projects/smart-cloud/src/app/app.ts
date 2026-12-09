import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ItemMenu, Shell } from '@performa/shared';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Shell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<pf-shell produto="Smart Cloud" descricao="Portal do cliente" layout="topo" [menu]="menu"><router-outlet /></pf-shell>`,
})
export class App {
  protected readonly menu: ItemMenu[] = [
    { rotulo: 'Início', rota: '/', icone: 'inicio' },
    { rotulo: 'Minha empresa', rota: '/empresa', icone: 'empresa' },
    { rotulo: 'Contatos', rota: '/contatos', icone: 'contatos' },
    { rotulo: 'Contratos', rota: '/contratos', icone: 'contratos' },
  ];
}
