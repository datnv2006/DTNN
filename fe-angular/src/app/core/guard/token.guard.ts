import { CanActivateFn } from '@angular/router';

export const tokenGuard: CanActivateFn = () => {
  // const cookieStorage = inject(CookieStorage);
  // const router = inject(Router);
  // const token = cookieStorage.get(TokenConstants.ACCESS_TOKEN) as string;
  // const refreshToken = cookieStorage.get(TokenConstants.REFRESH_TOKEN) as string;
  // let isValid = !!token && !!refreshToken;
  // if (!isValid) {
  //   router.navigate([ROUTE_PATHS.AUTH]);
  //   isValid = false;
  // }
  // return isValid;
  return true;
};
