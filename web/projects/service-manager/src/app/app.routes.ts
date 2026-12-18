import { inject } from '@angular/core';
import { CanActivateFn, Router, Routes } from '@angular/router';
import { Sessao } from '@performa/shared';

/** Vendas é do comercial e do administrador; quem abrir o link sem permissão volta para o Início. */
const podeVender: CanActivateFn = () => inject(Sessao).pode('vendas:ler') || inject(Router).createUrlTree(['/']);

/** Configurações é só do administrador; quem abrir o link sem permissão volta para Empresas. */
const podeConfigurar: CanActivateFn = () =>
  inject(Sessao).pode('configuracoes:ler') || inject(Router).createUrlTree(['/empresas']);

/** Financeiro é do administrador e do financeiro; quem abrir o link sem permissão volta para o Início. */
const podeFinanceiro: CanActivateFn = () =>
  inject(Sessao).pode('financeiro:ler') || inject(Router).createUrlTree(['/']);

const FIN = ' · Financeiro · Performa Service Manager';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    title: 'Início · Performa Service Manager',
    loadComponent: () => import('./painel/painel').then((m) => m.PainelDoTime),
  },
  {
    path: 'vendas',
    loadComponent: () => import('./vendas/modulo-vendas').then((m) => m.ModuloVendas),
    canActivate: [podeVender],
    children: [
      {
        path: '',
        title: 'Funil de vendas · Performa Service Manager',
        loadComponent: () => import('./vendas/funil').then((m) => m.Funil),
      },
      {
        path: 'tarefas',
        title: 'Tarefas de vendas · Performa Service Manager',
        loadComponent: () => import('./vendas/tarefas').then((m) => m.TarefasDeVendas),
      },
      {
        path: 'captura',
        title: 'Captura de leads · Performa Service Manager',
        loadComponent: () => import('./vendas/captura').then((m) => m.CapturaDeLeads),
      },
    ],
  },
  {
    path: 'vendas/leads/:id',
    title: 'Lead · Performa Service Manager',
    canActivate: [podeVender],
    loadComponent: () => import('./vendas/ficha-lead').then((m) => m.FichaLead),
  },
  {
    path: 'empresas',
    title: 'Empresas · Performa Service Manager',
    loadComponent: () => import('./empresas/lista-empresas').then((m) => m.ListaEmpresas),
  },
  {
    path: 'empresas/nova',
    title: 'Nova empresa · Performa Service Manager',
    loadComponent: () => import('./empresas/nova-empresa').then((m) => m.NovaEmpresa),
  },
  {
    path: 'empresas/:id',
    title: 'Ficha da empresa · Performa Service Manager',
    loadComponent: () => import('./empresas/ficha/ficha-empresa').then((m) => m.FichaEmpresa),
  },
  {
    path: 'empresas/:id/editar',
    title: 'Editar empresa · Performa Service Manager',
    loadComponent: () => import('./empresas/editar-empresa').then((m) => m.EditarEmpresa),
  },
  // Endereços antigos do contrato, de quando ele ficava dentro da empresa: o contrato agora mora em Contratos.
  {
    path: 'empresas/:empresaId/contratos/novo',
    redirectTo: ({ params }) => inject(Router).createUrlTree(['/contratos/novo'], { queryParams: { empresaId: params['empresaId'] } }),
  },
  {
    path: 'empresas/:empresaId/contratos/:contratoId',
    redirectTo: ({ params }) =>
      inject(Router).createUrlTree(['/contratos', params['contratoId']], { queryParams: { empresaId: params['empresaId'] } }),
  },
  {
    path: 'contratos',
    loadComponent: () => import('./contratos/modulo-contratos').then((m) => m.ModuloContratos),
    children: [
      {
        path: '',
        title: 'Contratos · Performa Service Manager',
        loadComponent: () => import('./contratos/lista-contratos').then((m) => m.ListaContratos),
      },
      {
        path: 'modelos',
        title: 'Modelos de contrato · Performa Service Manager',
        loadComponent: () => import('./modelos/lista-modelos').then((m) => m.ListaModelos),
      },
    ],
  },
  {
    path: 'contratos/modelos/novo',
    title: 'Novo modelo · Performa Service Manager',
    loadComponent: () => import('./modelos/editor-modelo').then((m) => m.EditorModelo),
  },
  {
    path: 'contratos/modelos/:id',
    title: 'Modelo de contrato · Performa Service Manager',
    loadComponent: () => import('./modelos/editor-modelo').then((m) => m.EditorModelo),
  },
  // Contrato: /contratos/novo?empresaId=... e /contratos/:contratoId?empresaId=... (a API do contrato é por empresa).
  // Fica em Contratos para o menu e a trilha mostrarem o módulo certo, viesse a pessoa da lista ou da ficha.
  {
    path: 'contratos/novo',
    title: 'Novo contrato · Performa Service Manager',
    loadComponent: () => import('./contratos/contrato').then((m) => m.ContratoPage),
  },
  {
    path: 'contratos/:contratoId',
    title: 'Contrato · Performa Service Manager',
    loadComponent: () => import('./contratos/contrato').then((m) => m.ContratoPage),
  },
  {
    path: 'agenda',
    title: 'Agenda · Performa Service Manager',
    loadComponent: () => import('./agenda/agenda').then((m) => m.Agenda),
  },
  {
    path: 'financeiro',
    loadComponent: () => import('./financeiro/modulo-financeiro').then((m) => m.ModuloFinanceiro),
    canActivate: [podeFinanceiro],
    children: [
      {
        path: '',
        pathMatch: 'full',
        title: 'Financeiro · Performa Service Manager',
        loadComponent: () => import('./financeiro/visao-geral').then((m) => m.VisaoGeralFinanceira),
      },
      { path: 'receitas', title: 'Receitas' + FIN, loadComponent: () => import('./financeiro/receitas').then((m) => m.Receitas) },
      { path: 'notas-fiscais', title: 'Notas fiscais' + FIN, loadComponent: () => import('./financeiro/notas-fiscais').then((m) => m.NotasFiscais) },
      { path: 'fechamento', title: 'Fechamento' + FIN, loadComponent: () => import('./financeiro/fechamento').then((m) => m.Fechamento) },
      { path: 'despesas', title: 'Despesas' + FIN, loadComponent: () => import('./financeiro/despesas').then((m) => m.Despesas) },
      {
        path: 'ativo',
        title: 'Ativo' + FIN,
        data: { grupos: ['ATIVO'] },
        loadComponent: () => import('./financeiro/contas-do-grupo').then((m) => m.ContasDoGrupo),
      },
      {
        path: 'passivo',
        title: 'Passivo' + FIN,
        data: { grupos: ['PASSIVO', 'PATRIMONIO_LIQUIDO'] },
        loadComponent: () => import('./financeiro/contas-do-grupo').then((m) => m.ContasDoGrupo),
      },
      { path: 'lancamentos', title: 'Lançamentos' + FIN, loadComponent: () => import('./financeiro/lancamentos').then((m) => m.Lancamentos) },
      {
        path: 'relatorios',
        title: 'Relatórios' + FIN,
        loadComponent: () => import('./financeiro/relatorios').then((m) => m.RelatoriosFinanceiros),
      },
      {
        path: 'plano-de-contas',
        title: 'Plano de contas' + FIN,
        loadComponent: () => import('./financeiro/plano-de-contas').then((m) => m.PlanoDeContas),
      },
    ],
  },
  {
    path: 'configuracoes',
    loadComponent: () => import('./configuracoes/modulo-configuracoes').then((m) => m.ModuloConfiguracoes),
    canActivate: [podeConfigurar],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'usuarios' },
      {
        path: 'usuarios',
        title: 'Usuários · Configurações · Performa Service Manager',
        loadComponent: () => import('./configuracoes/usuarios').then((m) => m.Usuarios),
      },
      {
        path: 'acesso',
        title: 'Acesso · Configurações · Performa Service Manager',
        loadComponent: () => import('./configuracoes/acesso').then((m) => m.Acesso),
      },
      {
        path: 'servicos',
        title: 'Serviços e preços · Configurações · Performa Service Manager',
        loadComponent: () => import('./configuracoes/servicos').then((m) => m.Servicos),
      },
      {
        path: 'integracoes',
        title: 'Integrações · Configurações · Performa Service Manager',
        loadComponent: () => import('./configuracoes/integracoes').then((m) => m.Integracoes),
      },
      {
        path: 'alertas',
        title: 'Alertas · Configurações · Performa Service Manager',
        loadComponent: () => import('./configuracoes/alertas').then((m) => m.Alertas),
      },
      {
        path: 'telefonia',
        title: 'Telefonia · Configurações · Performa Service Manager',
        loadComponent: () => import('./configuracoes/telefonia').then((m) => m.ConfigTelefonia),
      },
      {
        path: 'armazenamento',
        title: 'Armazenamento · Configurações · Performa Service Manager',
        loadComponent: () => import('./configuracoes/armazenamento').then((m) => m.ArmazenamentoDeArquivos),
      },
      {
        path: 'dados-da-performa',
        title: 'Dados da Performa · Configurações · Performa Service Manager',
        loadComponent: () => import('./configuracoes/dados-da-performa').then((m) => m.DadosDaPerforma),
      },
    ],
  },
  // Endereços antigos dos modelos, de antes de eles entrarem no módulo Contratos.
  { path: 'modelos', redirectTo: 'contratos/modelos' },
  { path: 'modelos/:id', redirectTo: 'contratos/modelos/:id' },
  { path: '**', redirectTo: 'empresas' },
];
