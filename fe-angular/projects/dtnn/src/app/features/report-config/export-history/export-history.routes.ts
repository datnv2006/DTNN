import { Routes } from '@angular/router';
import { ExportHistoryFacade } from './export-history.facade';
import { ExportHistoryService } from './services/export-history.service';
import { ExportHistoryStore } from './store/export-history.store';

export const EXPORT_HISTORY_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/export-history-list/export-history-list.component').then(
        (m) => m.ExportHistoryListComponent,
      ),
    providers: [ExportHistoryStore, ExportHistoryFacade, ExportHistoryService],
  },
];
