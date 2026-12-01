import { Routes } from '@angular/router';
import { ReportManagementFacade } from './report-management.facade';
import { ReportConfigService } from './services/report-config.service';
import { ReportParameterService } from './services/report-parameter.service';
import { ReportManagementStore } from './store/report-management.store';

export const REPORT_MANAGEMENT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/report-management-list/report-management-list.component').then(
        (m) => m.ReportManagementListComponent,
      ),
    providers: [ReportManagementStore, ReportManagementFacade, ReportConfigService, ReportParameterService],
  },
];
