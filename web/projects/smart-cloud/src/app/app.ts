import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ItemMenu, Shell } from '@performa/shared';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Shell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<pf-shell produto="Smart Cloud" [menu]="menu"><router-outlet /></pf-shell>`,
})
export class App {
  protected readonly menu: ItemMenu[] = [{ rotulo: 'Minha empresa', rota: '/' }];
}
