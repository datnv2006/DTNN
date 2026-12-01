import { Routes } from '@angular/router';
import { RegulationTypeFacade } from './regulation-type.facade';
import { RegulationTypeStore } from './store/regulation-type.store';
import { RegulationTypeService } from './services/regulation-type.service';

export const REGULATION_TYPE_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/regulation-type-list/regulation-type-list.component').then((c) => c.RegulationTypeListComponent),
    providers: [RegulationTypeStore, RegulationTypeFacade, RegulationTypeService],
  },
];
