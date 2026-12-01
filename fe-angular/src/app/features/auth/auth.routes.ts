import { Routes } from '@angular/router';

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
