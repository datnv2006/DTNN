import { Routes } from '@angular/router';
import { ConnectionFacade } from './connection.facade';
import { ConnectionService } from './services/connection.service';
import { ConnectionStore } from './store/connection.store';

/** Provider khai ở ROUTE, không `providedIn: 'root'` -> mỗi lần vào màn là state sạch (Rule §3). */
export const CONNECTION_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/connection-list/connection-list.component').then((m) => m.ConnectionListComponent),
    providers: [ConnectionStore, ConnectionFacade, ConnectionService],
  },
];
