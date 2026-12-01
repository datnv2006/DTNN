import type { Routes } from '@angular/router';
import { AuditLogFacade } from './audit-log.facade';
import { AuditLogService } from './services/audit-log.service';
import { AuditLogStore } from './store/audit-log.store';

export const AUDIT_LOG_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/audit-log-list/audit-log-list.component').then((m) => m.AuditLogListComponent),
    // Provide ở ROUTE (Rule §3, §5): state huỷ khi rời màn, không dính sang lần vào sau.
    providers: [AuditLogStore, AuditLogFacade, AuditLogService],
  },
];
