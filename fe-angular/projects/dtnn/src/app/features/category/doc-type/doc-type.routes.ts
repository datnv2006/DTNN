import { Routes } from '@angular/router';

import { DocTypeFacade } from './doc-type.facade';

import { DocTypeStore } from './store/doc-type.store';

import { DocTypeService } from './services/doc-type.service';

export const DOC_TYPE_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/doc-type-list/doc-type-list.component').then(
        (m) => m.DocTypeListComponent
      ),

    providers: [
      DocTypeStore,
      DocTypeFacade,
      DocTypeService,
    ],
  },
];