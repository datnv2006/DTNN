import type { Routes } from '@angular/router';
import { ROUTE_PATHS } from '@core/constants/router.const';
import { checkLoginGuard } from '@core/guard/check-login.guard';
import { tokenGuard } from '@core/guard/token.guard';

export const routes: Routes = [
  {
    path: ROUTE_PATHS.AUTH,
    loadChildren: () => import('./features/auth/auth.routes').then((m) => m.AUTH_ROUTES),
    canActivate: [checkLoginGuard],
  },
  {
    path: ROUTE_PATHS.APP_DASHBOARD,
    loadChildren: () => import('./features/dashboard/dashboard.routes').then((m) => m.DASHBOARD_ROUTES),
    canActivate: [tokenGuard],
  },

  {
    path: '',
    redirectTo: 'auth',
    pathMatch: 'full',
  },
  {
    path: '**',
    loadComponent: () => import('./page-not-found.component').then((m) => m.PageNotFoundComponent),
  },
];
