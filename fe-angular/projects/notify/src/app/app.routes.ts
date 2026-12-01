import type { Routes } from '@angular/router';
import { tokenGuard } from '@core/guard/token.guard';

/**
 * Route của app NOTIFY. File RIÊNG của project — đối tác KHÔNG gửi file này.
 *
 * <h2>Nhánh `auth`</h2>
 * Phải đứng TRƯỚC nhánh `''` và KHÔNG gắn `tokenGuard`: gắn guard vào chính trang đăng nhập là
 * vòng lặp chuyển hướng ngay lập tức. `/auth/sso/callback` cũng nằm trong nhánh này nên đường
 * quay về từ Keycloak không bị guard chặn khi cookie chưa kịp ghi.
 *
 * <h2>Vì sao route ngắn (`/template` chứ không `/notify/template`)</h2>
 * Tiền tố `/notify` là của **gateway** (`Path=/notify/**` + `StripPrefix=1`), không phải của app.
 * App này deploy ở origin riêng (cổng 8100) nên route trong app không cần lặp lại tiền tố đó.
 * ⚠️ Nhờ vậy route Angular và đường API (`/notify/api/...`) KHÔNG trùng tiền tố — tránh đúng cái
 * bẫy mà `nginx.conf` và `proxy.notify.json` đang cảnh báo.
 */
export const routes: Routes = [
  {
    path: 'auth',
    loadChildren: () => import('./features/auth/auth.routes').then((m) => m.AUTH_ROUTES),
  },
  {
    path: '',
    canActivate: [tokenGuard],
    loadComponent: () => import('./layout/notify-layout.component').then((m) => m.NotifyLayoutComponent),
    children: [
      {
        path: 'template',
        loadChildren: () => import('./features/template/template.routes').then((m) => m.TEMPLATE_ROUTES),
      },
      {
        // Danh muc ung dung nhan thong bao (NTF_CLIENT_APP) — app WEB/MOBILE, dia chi goc, khoa Firebase.
        path: 'client-app',
        loadChildren: () => import('./features/client-app/client-app.routes').then((m) => m.CLIENT_APP_ROUTES),
      },
      {
        // Man tra cuu log gui thong bao — Mongo `notify_send_log`.
        //
        // ⚠️ Man QUAN TRI: tra log gui cua MOI nguoi kem noi dung da render (ho ten, so ho so,
        // so dien thoai). Hop thu rieng cua tung nguoi la endpoint KHAC (`/inbox/**`, luon loc
        // theo nguoi dang dang nhap) va chua co man rieng.
        path: 'send-log',
        loadChildren: () => import('./features/send-log/send-log.routes').then((m) => m.SEND_LOG_ROUTES),
      },
      {
        path: '',
        redirectTo: 'template',
        pathMatch: 'full',
      },
    ],
  },
  {
    path: '**',
    redirectTo: '',
  },
];
