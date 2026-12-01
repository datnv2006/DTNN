import type { Routes } from '@angular/router';

export const MINISTRY_ROUTES: Routes = [
    {
    path: 'ministry-quality-check',
    loadComponent: () =>
      import('./ministry-quality-check/ministry-quality-check.component').then((m) => m.MinistryQualityCheckComponent),
  },
  {
    path: 'ministry-opening-stock',
    loadChildren: () =>
      import('./ministry-opening-stock/ministry-opening-stock.routes').then((m) => m.MINISTRY_OPENING_STOCK_ROUTES),
  },
];