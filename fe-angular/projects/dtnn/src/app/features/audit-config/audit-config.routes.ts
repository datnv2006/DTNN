import type { Routes } from '@angular/router';
import { AuditConfigFacade } from './audit-config.facade';
import { AuditConfigService } from './services/audit-config.service';
import { AuditConfigStore } from './store/audit-config.store';

export const AUDIT_CONFIG_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/audit-config-list/audit-config-list.component').then((m) => m.AuditConfigListComponent),
    providers: [AuditConfigStore, AuditConfigFacade, AuditConfigService],
  },
];
