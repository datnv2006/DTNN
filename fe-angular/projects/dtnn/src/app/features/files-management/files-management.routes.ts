import { Routes } from '@angular/router';

import { FilesManagementFacade } from './files-management.facade';
import { FilesManagementService } from './services/files-management.service';
import { FilesManagementStore } from './store/files-management.store';

export const FILES_MANAGEMENT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/files-management-list/files-management-list.component').then(
        (m) => m.FilesManagementListComponent,
      ),
    providers: [FilesManagementStore, FilesManagementFacade, FilesManagementService],
  },
];
