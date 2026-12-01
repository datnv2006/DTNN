import { Routes } from '@angular/router';
import { StrategicService } from './services/strategic.service';
import { StrategicStore } from './store/strategic.store';
import { StrategicFacade } from './strategic.facade';
export const STRATEGIC_MANAGEMENT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () => import('./pages/strategic-management-list/strategic-management-list.component').then((m) => m.StrategicManagementListComponent),
    providers: [StrategicStore,StrategicFacade,StrategicService],
  },
];