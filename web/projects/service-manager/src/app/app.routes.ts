import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'empresas' },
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
  { path: '**', redirectTo: 'empresas' },
];
