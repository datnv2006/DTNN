import { Routes } from '@angular/router';

/**
 * Nhóm route của các màn **Báo cáo chất lượng** (`/report/quality/...`).
 *
 * Mỗi báo cáo một route con lazy-load và một thư mục tự chứa đủ (components, constants, dto, pages,
 * services, store, utils) — không có thư mục dùng chung giữa các báo cáo.
 */
export const QUALITY_REPORT_ROUTES: Routes = [
  {
    path: 'rice-receipt',
    loadChildren: () => import('./rice-receipt/rice-receipt.routes').then((m) => m.RICE_RECEIPT_ROUTES),
  },
];
