import type { Routes } from '@angular/router';

export const JOBRUNR_ROUTES: Routes = [
  {
    path: 'thread-management',
    loadChildren: () =>
      import('./thread-management/thread-management.routes').then((module) => module.THREAD_MANAGEMENT_ROUTES),
  },
  {
    path: 'monitoring',
    loadChildren: () =>
      import('./monitoring/monitoring.routes').then((module) => module.MONITORING_ROUTES),
  },
];
