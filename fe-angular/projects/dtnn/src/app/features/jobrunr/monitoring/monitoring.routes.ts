import type { Routes } from '@angular/router';

export const MONITORING_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/monitoring-page/monitoring-page.component').then(
        (m) => m.MonitoringPageComponent,
      ),
  },
];
