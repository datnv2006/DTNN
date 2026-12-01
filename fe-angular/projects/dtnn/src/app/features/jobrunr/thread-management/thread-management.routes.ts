import { Routes } from '@angular/router';
import { ThreadManagementService } from './services/thread-management.service';
import { ThreadManagementStore } from './store/thread-management.store';
import { ThreadManagementFacade } from './thread-management.facade';

export const THREAD_MANAGEMENT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/thread-management-page/thread-management-page.component').then(
        (module) => module.ThreadManagementPageComponent,
      ),
    providers: [ThreadManagementStore, ThreadManagementFacade, ThreadManagementService],
  },
];
