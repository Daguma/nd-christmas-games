import { Route } from '@angular/router';

export const appRoutes: Route[] = [
  { path: '', title: 'Christmas Games', loadComponent: () => import('./home/home').then((m) => m.Home) },
  { path: '**', redirectTo: '' },
];
