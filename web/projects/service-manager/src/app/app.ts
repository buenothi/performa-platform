import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ItemMenu, Shell } from '@performa/shared';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Shell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<pf-shell produto="Service Manager" layout="lateral" [menu]="menu"><router-outlet /></pf-shell>`,
})
export class App {
  // Contratos, Templates, Catálogo, Usuários e Auditoria entram no menu quando os módulos chegarem.
  protected readonly menu: ItemMenu[] = [{ rotulo: 'Empresas', rota: '/empresas' }];
}
