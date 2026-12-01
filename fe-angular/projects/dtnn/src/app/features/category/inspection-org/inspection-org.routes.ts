import { Routes } from '@angular/router';
import { InspectionOrgFacade } from './inspection-org.facade';
import { InspectionOrgService } from './services/inspection-org.service';
import { InspectionOrgStore } from './store/inspection-org.store';

export const INSPECTION_ORG_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/inspection-org-list/inspection-org-list.component').then((m) => m.InspectionOrgListComponent),
    providers: [InspectionOrgStore, InspectionOrgFacade, InspectionOrgService],
  },
];
