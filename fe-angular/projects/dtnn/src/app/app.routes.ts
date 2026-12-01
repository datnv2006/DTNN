import type { Routes } from '@angular/router';
import { tokenGuard } from '@core/guard/token.guard';
import { MyWorkService } from './features/my-work/services/my-work.service';

/**
 * Route của app DTNN. File RIÊNG của project — đối tác KHÔNG gửi file này.
 *
 * Trước khi tách, 2 route dưới đây nằm trong `src/app/app.routes.ts` (file đối tác gửi), nên mỗi
 * lần copy base mới là mất → `/workflow/*` và `/category/*` ra trang 404.
 *
 * Đường dẫn giữ NGUYÊN `/category/**` và `/workflow/**` như trước khi tách: link đã chia sẻ,
 * bookmark, và deep-link `?mode=create&id=…` của designer vẫn dùng được y nguyên.
 *
 * <h2>Nhánh `auth` (2026-09-03)</h2>
 * Phải đứng TRƯỚC nhánh `''` và KHÔNG gắn `tokenGuard`: gắn guard vào chính trang đăng nhập là
 * vòng lặp chuyển hướng ngay lập tức. `/auth/sso/callback` cũng nằm trong nhánh này nên đường
 * quay về từ Keycloak không bị guard chặn khi cookie chưa kịp ghi.
 */
export const routes: Routes = [
  {
    path: 'auth',
    loadChildren: () => import('./features/auth/auth.routes').then((m) => m.AUTH_ROUTES),
  },
  {
    path: '',
    canActivate: [tokenGuard],
    loadComponent: () => import('./layout/dtnn-layout.component').then((m) => m.DtnnLayoutComponent),
    children: [
      {
        path: 'jobrunr',
        loadChildren: () => import('./features/jobrunr/jobrunr.routes').then((m) => m.JOBRUNR_ROUTES),
      },
      {
        path: 'category',
        loadChildren: () => import('./features/category/category.routes').then((m) => m.CATEGORY_ROUTES),
      },
      {
        path: 'workflow',
        loadChildren: () => import('./features/workflow/workflow.routes').then((m) => m.WORKFLOW_ROUTES),
      },
      {
        // Quản lý văn bản — Quyết định · Tờ trình · Công văn nhập/xuất. Gọi API config-engine `/document-management`.
        path: 'document-management',
        loadChildren: () =>
          import('./features/document-management/document-management.routes').then((m) => m.DOCUMENT_MANAGEMENT_ROUTES),
      },
      {
        // Nhóm Lưu kho của Quản lý nhập hàng (Thẻ kiểm kê…) — mục menu "Quản lý nhập hàng" > "Lưu kho".
        path: 'storage',
        loadChildren: () => import('./features/storage/storage.routes').then((m) => m.STORAGE_ROUTES),
      },
      {
        /** Khối Tra cứu (TRA_CUU_NAV) — Tra cứu nhật ký bảo quản, hàng tồn kho... */
        path: 'lookup',
        loadChildren: () => import('./features/lookup/lookup.routes').then((m) => m.LOOKUP_ROUTES),
      },
      {
        /**
         * Phân hệ Quản lý chất lượng hàng — 7 màn của nhóm menu cùng tên
         * (`layout/dtnn-menu.const.ts`), gọi `inventory-service` (tên cũ control-quality) qua
         * predicate `/inventory/**` của api-gateway. Đường dẫn con dùng tiếng Việt không dấu để khớp 1-1 với thư mục prototype
         * ở `Business/modules/nhap-hang-du-tru-quoc-gia/QL-chat-luong/`.
         */
        path: 'quality',
        loadChildren: () => import('./features/quality/quality.routes').then((m) => m.QUALITY_ROUTES),
      },
      {
        // Phân hệ báo cáo động — gộp từ repo report-tool 2026-08-22.
        path: 'report',
        loadChildren: () =>
          import('./features/report-config/report-config.routes').then((m) => m.REPORT_CONFIG_ROUTES),
      },
      {
        // Cấu hình bật/tắt audit theo bảng — chuyển từ app `log` sang đây 2026-09-09 (PM muốn gộp
        // chung menu với phân quyền dữ liệu, xem dtnn-menu.const.ts nhóm "Hệ thống" > "Quản lý phân quyền & log").
        path: 'audit-config',
        loadChildren: () =>
          import('./features/audit-config/audit-config.routes').then((m) => m.AUDIT_CONFIG_ROUTES),
      },
      {
        // Quản lý phân quyền dữ liệu — Rule & Assignment (2026-09-10)
        path: 'permission-config',
        loadChildren: () =>
          import('./features/permission-config/permission-config.routes').then((m) => m.PERMISSION_CONFIG_ROUTES),
      },
      {
        // Hệ thống › Số dư khởi tạo (29/10)
        path: 'opening-balance',
        loadComponent: () =>
          import('./features/opening-balance/opening-balance.component').then((m) => m.OpeningBalanceComponent),
      },
      {
        path: 'warehouse-permission',
        loadComponent: () =>
          import('./features/warehouse-permission/warehouse-permission.component').then((m) => m.WarehousePermissionComponent),
      },
      {
        path: 'document-dynamic',
        loadChildren: () =>
          import('./features/document-dynamic/document-dynamic.routes').then(
            (m) => m.DOCUMENT_DYNAMIC_ROUTES,
          ),
      },
      {
        // Quản lý menu động (2026-09-24)
        path: 'menu-item',
        loadChildren: () =>
          import('./features/menu-item/menu-item.routes').then((m) => m.MENU_ITEM_ROUTES),
      },
      {
        path: 'users-management',
        loadChildren: () =>
          import('./features/users-management/users-management.routes').then(
            (m) => m.USERS_MANAGEMENT_ROUTES,
          ),
      },
       {
        path: 'files-management',
        loadChildren: () =>
          import('./features/files-management/files-management.routes').then(
            (m) => m.FILES_MANAGEMENT_ROUTES,
          ),
      },
      {
        // Trang chủ = "Việc của tôi" (hanx chốt 12/10, trước đó chuyển hướng sang `workflow/process-list`).
        path: '',
        pathMatch: 'full',
        loadComponent: () =>
          import('./features/my-work/pages/my-work-page/my-work-page.component').then((m) => m.MyWorkPageComponent),
        providers: [MyWorkService],
      },
      {
        //Bộ/Ngành
        path: 'ministry',
        loadChildren: () =>
          import('./features/ministry/ministry.routes').then(
            (m) => m.MINISTRY_ROUTES,
          ),
      }
    ],
  },
  {
    path: '**',
    redirectTo: '',
  },
];
