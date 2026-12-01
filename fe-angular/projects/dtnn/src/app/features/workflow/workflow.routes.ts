import { Routes } from '@angular/router';

export const WORKFLOW_ROUTES: Routes = [
  {
    path: 'process-list',
    loadChildren: () =>
      import('./process-list/process-list.routes').then((m) => m.PROCESS_LIST_ROUTES),
  },
];
