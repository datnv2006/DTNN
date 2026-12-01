import type { Routes } from '@angular/router';
import { HttpLogFacade } from './http-log.facade';
import { HttpLogService } from './services/http-log.service';
import { HttpLogStore } from './store/http-log.store';

export const HTTP_LOG_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/http-log-list/http-log-list.component').then((m) => m.HttpLogListComponent),
    // Provide ở ROUTE (Rule §3, §5): state huỷ khi rời màn, không dính sang lần vào sau.
    providers: [HttpLogStore, HttpLogFacade, HttpLogService],
  },
];
