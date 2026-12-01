import { Routes } from '@angular/router';

import { DossierTypeFacade } from './dossier-type.facade';

import { DossierTypeStore } from './store/dossier-type.store';

import { DossierTypeService } from './services/dossier-type.service';

export const DOSSIER_TYPE_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/dossier-type-list/dossier-type-list.component').then(
        (m) => m.DossierTypeListComponent
      ),
    providers: [DossierTypeStore, DossierTypeFacade, DossierTypeService],
  },
];