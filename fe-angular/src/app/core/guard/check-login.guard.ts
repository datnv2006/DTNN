import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { ROUTE_PATHS } from '@core/constants/router.const';
import { TokenConstants } from '@core/constants/token.const';
import { CookieStorage } from '@core/storage/impl/cookie-impl';

export const checkLoginGuard: CanActivateFn = () => {
  let hasValidRequest = false;
  const cookieStorage = inject(CookieStorage);
  const router = inject(Router);
  const token = cookieStorage.get(TokenConstants.ACCESS_TOKEN) as string;
  const refreshToken = cookieStorage.get(TokenConstants.REFRESH_TOKEN) as string;
  const isValid = !!token && !!refreshToken;
  if (isValid) {
    router.navigate([ROUTE_PATHS.APP_DASHBOARD]);
  } else {
    hasValidRequest = true;
  }
  return hasValidRequest;
};
