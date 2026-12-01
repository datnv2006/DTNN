import { Routes } from '@angular/router';

/**
 * Nhóm route của phân hệ **Báo cáo động** (gộp từ repo `report-tool` 2026-08-22).
 *
 * Mỗi màn lazy-load riêng; provider (Store / Facade / Service) khai ở route con để mỗi lần vào
 * màn là state sạch (Rule/frontend-angular.md §3, §5).
 */
export const REPORT_CONFIG_ROUTES: Routes = [
  {
    path: 'connection',
    loadChildren: () => import('./connection/connection.routes').then((m) => m.CONNECTION_ROUTES),
  },
  {
    path: 'api-config',
    loadChildren: () => import('./api-config/api-config.routes').then((m) => m.API_CONFIG_ROUTES),
  },
  {
    path: 'group',
    loadChildren: () => import('./report-group/report-group.routes').then((m) => m.REPORT_GROUP_ROUTES),
  },
  {
    path: 'management',
    loadChildren: () =>
      import('./report-management/report-management.routes').then((m) => m.REPORT_MANAGEMENT_ROUTES),
  },
  {
    path: 'viewer',
    loadChildren: () => import('./report-viewer/report-viewer.routes').then((m) => m.REPORT_VIEWER_ROUTES),
  },
  {
    path: 'history',
    loadChildren: () =>
      import('./export-history/export-history.routes').then((m) => m.EXPORT_HISTORY_ROUTES),
  },
  {
    // Báo cáo chất lượng có màn riêng (bộ lọc, lập, lưu) thay cho màn Xem/Xuất dùng chung.
    path: 'quality',
    loadChildren: () =>
      import('./quality-report/quality-report.routes').then((m) => m.QUALITY_REPORT_ROUTES),
  },
  {
    path: '',
    redirectTo: 'viewer',
    pathMatch: 'full',
  },
];
