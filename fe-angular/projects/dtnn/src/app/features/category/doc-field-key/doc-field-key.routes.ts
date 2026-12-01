import type { Routes } from '@angular/router';
import { DocFieldKeyFacade } from './doc-field-key.facade';
import { DocFieldKeyService } from './services/doc-field-key.service';
import { DocFieldKeyStore } from './store/doc-field-key.store';

export const DOC_FIELD_KEY_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/doc-field-key-list/doc-field-key-list.component').then((m) => m.DocFieldKeyListComponent),
    providers: [DocFieldKeyStore, DocFieldKeyFacade, DocFieldKeyService],
  },
];
