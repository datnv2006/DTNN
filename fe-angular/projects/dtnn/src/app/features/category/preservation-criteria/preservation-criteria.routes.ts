import { Routes } from '@angular/router';
import { PreservationCriteriaFacade } from './preservation-criteria.facade';
import { PreservationCriteriaStore } from './store/preservation-criteria.store';
import { PreservationCriteriaService } from './services/preservation-criteria.service';

export const PRESERVATION_CRITERIA_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/preservation-criteria-list/preservation-criteria-list.component').then((c) =>
        c.PreservationCriteriaListComponent),
    providers: [PreservationCriteriaStore, PreservationCriteriaFacade, PreservationCriteriaService],
  },
];