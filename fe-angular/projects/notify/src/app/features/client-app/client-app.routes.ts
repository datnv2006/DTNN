import type { Routes } from '@angular/router';
import { ClientAppFacade } from './client-app.facade';
import { ClientAppService } from './services/client-app.service';
import { ClientAppStore } from './store/client-app.store';

export const CLIENT_APP_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/client-app-list/client-app-list.component').then((m) => m.ClientAppListComponent),
    // Provide ở ROUTE (Rule §3, §5): state huỷ khi rời màn. Thêm/sửa/xem mở DIALOG, không có route con.
    providers: [ClientAppStore, ClientAppFacade, ClientAppService],
  },
];
