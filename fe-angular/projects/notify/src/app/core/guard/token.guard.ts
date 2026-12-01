import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { ROUTE_PATHS } from '@core/constants/router.const';
import { TokenConstants } from '@core/constants/token.const';
import { CookieStorage } from '@core/storage/impl/cookie-impl';

/**
 * Chặn mọi route nghiệp vụ khi chưa đăng nhập.
 *
 * File RIÊNG của project DTNN. Bản cùng tên ở `src/app/core/guard/token.guard.ts` (của đối tác)
 * bị comment sạch ruột và luôn `return true` — bê nguyên sang là app không chặn gì cả.
 *
 * Chỉ kiểm SỰ TỒN TẠI của cookie, cố ý không tự giải mã token để kiểm hạn: hết hạn thì
 * `AppInterceptor` bắt 401 và gọi refresh (có single-flight), guard đoán trước chỉ làm hai nơi
 * cùng quyết định một việc và lệch nhau.
 *
 * ⚠️ Đây là chốt chặn phía GIAO DIỆN, không phải chốt bảo mật. Ai cũng xoá được cookie hoặc gọi
 * thẳng API. Việc chặn thật nằm ở BE (`backend.security.require-authentication`).
 */
export const tokenGuard: CanActivateFn = (_route, state) => {
  const cookieStorage = inject(CookieStorage);
  const router = inject(Router);

  const accessToken = cookieStorage.get(TokenConstants.ACCESS_TOKEN) as string | null;
  const refreshToken = cookieStorage.get(TokenConstants.REFRESH_TOKEN) as string | null;

  if (accessToken && refreshToken) {
    return true;
  }

  // Nhớ trang đang muốn vào để sau khi đăng nhập quay lại đúng chỗ.
  return router.createUrlTree([ROUTE_PATHS.AUTH], {
    queryParams: state.url && state.url !== '/' ? { returnUrl: state.url } : undefined,
  });
};
