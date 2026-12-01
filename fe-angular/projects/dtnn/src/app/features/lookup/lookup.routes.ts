import type { Routes } from '@angular/router';
import { QualityOptionService } from '../quality/shared/services/quality-option.service';
import { PreservationDiaryFacade } from './preservation-diary/preservation-diary.facade';
import { PreservationDiaryService } from './preservation-diary/services/preservation-diary.service';
import { PreservationDiaryStore } from './preservation-diary/store/preservation-diary.store';
import { StockInventoryService } from './stock-inventory/services/stock-inventory.service';
import { StockInventoryFacade } from './stock-inventory/stock-inventory.facade';
import { StockInventoryStore } from './stock-inventory/store/stock-inventory.store';
import { StockMovementService } from './stock-movement/stock-movement.service';

/**
 * Route của phân hệ **Tra cứu** (lookup).
 *
 * Màn Tra cứu nhật ký bảo quản được chuyển từ Quản lý chất lượng sang khối Tra cứu theo đặc tả 01/10
 * (`menu-list.md` & `tra-cuu-nhat-ky-bao-quan.md`).
 */
export const LOOKUP_ROUTES: Routes = [
  {
    path: 'tra-cuu-lich-su-bien-dong-hang',
    loadComponent: () => import('./stock-movement/stock-movement.component').then((m) => m.StockMovementComponent),
    providers: [QualityOptionService, StockMovementService],
  },
  {
    path: 'tra-cuu-nhat-ky-bao-quan',
    loadComponent: () =>
      import('./preservation-diary/pages/preservation-diary-list/preservation-diary-list.component').then(
        (m) => m.PreservationDiaryListComponent,
      ),
    providers: [PreservationDiaryService, PreservationDiaryStore, PreservationDiaryFacade, QualityOptionService],
  },
  {
    /** Tra cứu hàng tồn kho — `tra-cuu-hang-ton-kho.md`. */
    path: 'tra-cuu-hang-ton-kho',
    loadComponent: () =>
      import('./stock-inventory/pages/stock-inventory-list/stock-inventory-list.component').then(
        (m) => m.StockInventoryListComponent,
      ),
    providers: [StockInventoryService, StockInventoryStore, StockInventoryFacade],
  },
  {
    path: '',
    redirectTo: 'tra-cuu-nhat-ky-bao-quan',
    pathMatch: 'full',
  },
];
