import type { Routes } from '@angular/router';

/**
 * Route đăng nhập của app DTNN.
 *
 * `sso/callback` phải khớp `environment.callbackUrl` (`/auth/sso/callback`) — FE gửi chính giá trị
 * đó cho BE làm `redirect_uri`, và nó phải có trong "Valid redirect URIs" của client trên Keycloak.
 * Đổi đường dẫn ở đây là phải đổi đồng thời cả 3 nơi.
 */
export const AUTH_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () => import('./pages/login/login.component').then((m) => m.LoginComponent),
  },
  {
    path: 'sso/callback',
    loadComponent: () =>
      import('./pages/login-callback/login-callback.component').then((m) => m.LoginCallbackComponent),
  },
];
