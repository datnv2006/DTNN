import type { Routes } from '@angular/router';
import { MinistryOpeningStockFacade } from './ministry-opening-stock.facade';
import { MinistryOpeningStockStore } from './store/ministry-opening-stock.store';

/**
 * Route **Tồn kho ban đầu của Bộ/Ngành** (`/ministry/ministry-opening-stock`, khớp mục menu `TK_BD_BO_NGANH` trong DB).
 *
 * Store/Facade khai ở `providers` của route nên chỉ sống khi màn đang mở; các service là `providedIn: 'root'`
 * vì popup mở qua `CommonDialogService` cũng dùng.
 */
export const MINISTRY_OPENING_STOCK_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/ministry-opening-stock-list/ministry-opening-stock-list.component').then(
        (m) => m.MinistryOpeningStockListComponent,
      ),
    providers: [MinistryOpeningStockStore, MinistryOpeningStockFacade],
  },
];
