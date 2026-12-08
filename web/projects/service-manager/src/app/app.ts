import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ItemMenu, Sessao, Shell } from '@performa/shared';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Shell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<pf-shell produto="Service Manager" layout="lateral" [menu]="menu()"><router-outlet /></pf-shell>`,
})
export class App {
  private readonly sessao = inject(Sessao);

  // Catálogo, Usuários e Auditoria entram no menu quando os módulos chegarem.
  // Modelos de contrato ficam numa aba dentro de Contratos (ver ModuloContratos).
  protected readonly menu = computed<ItemMenu[]>(() => {
    this.sessao.me(); // recalcula quando a sessão carrega
    const itens: ItemMenu[] = [{ rotulo: 'Empresas', rota: '/empresas', icone: 'empresa' }];
    if (this.sessao.pode('contratos:ler')) itens.push({ rotulo: 'Contratos', rota: '/contratos', icone: 'contratos' });
    return itens;
  });
}
