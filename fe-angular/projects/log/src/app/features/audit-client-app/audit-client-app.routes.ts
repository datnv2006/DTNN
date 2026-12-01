import type { Routes } from '@angular/router';
import { AuditClientAppFacade } from './audit-client-app.facade';
import { AuditClientAppService } from './services/audit-client-app.service';
import { AuditClientAppStore } from './store/audit-client-app.store';

export const AUDIT_CLIENT_APP_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/audit-client-app-list/audit-client-app-list.component').then(
        (m) => m.AuditClientAppListComponent,
      ),
    // Provide ở ROUTE (Rule §3, §5): state huỷ khi rời màn. Thêm/sửa/xem mở DIALOG, không có route con.
    providers: [AuditClientAppStore, AuditClientAppFacade, AuditClientAppService],
  },
];
