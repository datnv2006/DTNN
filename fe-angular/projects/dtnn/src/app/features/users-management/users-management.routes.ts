import type { Routes } from '@angular/router';
import { UsersManagementFacade } from './users-management.facade';
import { UsersManagementService } from './services/users-management.service';
import { UsersManagementStore } from './store/users-management.store';

export const USERS_MANAGEMENT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/users-management-list/users-management-list.component').then((m) => m.UsersManagementListComponent),
    providers: [UsersManagementStore, UsersManagementFacade, UsersManagementService],
  },
];