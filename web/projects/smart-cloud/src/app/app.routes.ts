import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    title: 'Minha empresa · Performa Smart Cloud',
    loadComponent: () => import('./minha-empresa/minha-empresa').then((m) => m.MinhaEmpresa),
  },
  { path: '**', redirectTo: '' },
];
