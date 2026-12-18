import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ItemMenu, Sessao, Shell } from '@performa/shared';
import { PainelSoftphone } from './telefonia/painel-softphone';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Shell, PainelSoftphone],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<pf-shell produto="Service Manager" descricao="Área do time Performa" layout="lateral" [menu]="menu()"><router-outlet /></pf-shell>
    <!-- Fora das rotas: a ligação continua enquanto a pessoa navega. -->
    <app-painel-softphone />`,
})
export class App {
  private readonly sessao = inject(Sessao);

  // Catálogo e Auditoria entram no menu quando os módulos chegarem. Usuários ficam em Configurações.
  // Modelos de contrato ficam numa aba dentro de Contratos (ver ModuloContratos).
  protected readonly menu = computed<ItemMenu[]>(() => {
    this.sessao.me(); // recalcula quando a sessão carrega
    const itens: ItemMenu[] = [
      { rotulo: 'Início', rota: '/', icone: 'inicio' },
    ];
    // Vendas vem antes de Empresas: é onde o cliente nasce (lead ganho vira empresa).
    if (this.sessao.pode('vendas:ler')) itens.push({ rotulo: 'Vendas', rota: '/vendas', icone: 'vendas' });
    itens.push({ rotulo: 'Empresas', rota: '/empresas', icone: 'empresa' });
    if (this.sessao.pode('contratos:ler')) itens.push({ rotulo: 'Contratos', rota: '/contratos', icone: 'contratos' });
    if (this.sessao.pode('agenda:usar')) itens.push({ rotulo: 'Agenda', rota: '/agenda', icone: 'agenda' });
    if (this.sessao.pode('financeiro:ler')) itens.push({ rotulo: 'Financeiro', rota: '/financeiro', icone: 'financeiro' });
    // Sempre por último: usuários do time e ajustes centralizados, só para o administrador.
    if (this.sessao.pode('configuracoes:ler')) itens.push({ rotulo: 'Configurações', rota: '/configuracoes', icone: 'configuracoes' });
    return itens;
  });
}
