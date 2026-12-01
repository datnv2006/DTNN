import type { Routes } from '@angular/router';
import { tokenGuard } from '@core/guard/token.guard';

/**
 * Route của app LOG. File RIÊNG của project — đối tác KHÔNG gửi file này.
 *
 * <h2>Nhánh `auth`</h2>
 * Phải đứng TRƯỚC nhánh `''` và KHÔNG gắn `tokenGuard`: gắn guard vào chính trang đăng nhập là
 * vòng lặp chuyển hướng ngay lập tức. `/auth/sso/callback` cũng nằm trong nhánh này nên đường
 * quay về từ Keycloak không bị guard chặn khi cookie chưa kịp ghi.
 *
 * <h2>Vì sao route ngắn (`/audit-log` chứ không `/log/audit-log`)</h2>
 * Tiền tố `/log` là của **gateway** (`Path=/log/**` + `StripPrefix=1`), không phải của app. App
 * này deploy ở origin riêng (cổng 8101) nên route trong app không cần lặp lại tiền tố đó.
 * ⚠️ Nhờ vậy route Angular và đường API (`/log/api/...`) KHÔNG trùng tiền tố — tránh đúng cái
 * bẫy mà `nginx.conf` và `proxy.log.json` đang cảnh báo.
 */
export const routes: Routes = [
  {
    path: 'auth',
    loadChildren: () => import('./features/auth/auth.routes').then((m) => m.AUTH_ROUTES),
  },
  {
    path: '',
    canActivate: [tokenGuard],
    loadComponent: () => import('./layout/log-layout.component').then((m) => m.LogLayoutComponent),
    children: [
      {
        path: 'audit-log',
        loadChildren: () => import('./features/audit-log/audit-log.routes').then((m) => m.AUDIT_LOG_ROUTES),
      },
      {
        path: 'http-log',
        loadChildren: () => import('./features/http-log/http-log.routes').then((m) => m.HTTP_LOG_ROUTES),
      },
      {
        path: 'audit-client-app',
        loadChildren: () =>
          import('./features/audit-client-app/audit-client-app.routes').then((m) => m.AUDIT_CLIENT_APP_ROUTES),
      },
      {
        path: '',
        redirectTo: 'audit-log',
        pathMatch: 'full',
      },
    ],
  },
  {
    path: '**',
    redirectTo: '',
  },
];
