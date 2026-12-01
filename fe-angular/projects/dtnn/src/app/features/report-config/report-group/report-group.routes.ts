import { Routes } from '@angular/router';
import { ReportGroupFacade } from './report-group.facade';
import { ReportGroupService } from './services/report-group.service';
import { ReportGroupStore } from './store/report-group.store';

export const REPORT_GROUP_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/report-group-list/report-group-list.component').then((m) => m.ReportGroupListComponent),
    providers: [ReportGroupStore, ReportGroupFacade, ReportGroupService],
  },
];
