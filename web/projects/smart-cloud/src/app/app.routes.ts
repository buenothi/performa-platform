import { Routes } from '@angular/router';

export const routes: Routes = [
  // Página pública de captura de leads (sem login; ver App e app.config).
  {
    path: 'conhecer',
    title: 'Fale com a Performa',
    loadComponent: () => import('./conhecer/conhecer').then((m) => m.Conhecer),
  },
  {
    path: '',
    pathMatch: 'full',
    title: 'Início · Performa Smart Cloud',
    loadComponent: () => import('./inicio/inicio').then((m) => m.Inicio),
  },
  {
    path: 'empresa',
    title: 'Minha empresa · Performa Smart Cloud',
    loadComponent: () => import('./empresa/minha-empresa').then((m) => m.MinhaEmpresa),
  },
  {
    path: 'contatos',
    title: 'Contatos · Performa Smart Cloud',
    loadComponent: () => import('./contatos/meus-contatos').then((m) => m.MeusContatos),
  },
  {
    path: 'contratos',
    title: 'Contratos · Performa Smart Cloud',
    loadComponent: () => import('./contratos/meus-contratos').then((m) => m.MeusContratos),
  },
  {
    path: 'contratos/:id',
    title: 'Contrato · Performa Smart Cloud',
    loadComponent: () => import('./contratos/meu-contrato').then((m) => m.MeuContrato),
  },
  {
    path: 'faturas',
    title: 'Faturas · Performa Smart Cloud',
    loadComponent: () => import('./faturas/minhas-faturas').then((m) => m.MinhasFaturas),
  },
  { path: '**', redirectTo: '' },
];
