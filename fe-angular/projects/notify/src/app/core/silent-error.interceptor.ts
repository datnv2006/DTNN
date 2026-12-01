import { HttpContextToken, HttpErrorResponse, HttpEvent, HttpHandlerFn, HttpRequest } from '@angular/common/http';
import { catchError, throwError, type Observable } from 'rxjs';

/**
 * Đặt `true` trên `HttpContext` của lời gọi nào tự xử lý lỗi (hiện lỗi tại chỗ / thử lại ngầm)
 * để KHÔNG bật toast lỗi toàn cục.
 */
export const SKIP_ERROR_TOAST = new HttpContextToken<boolean>(() => false);

/**
 * Lỗi HTTP đã được "giấu" khỏi toast. Bản gốc nằm ở `response`; `status` chép ra cho tiện so.
 * Caller muốn phân nhánh theo mã lỗi thì `instanceof SilentHttpError` rồi đọc `status`.
 */
export class SilentHttpError extends Error {
  readonly status: number;

  constructor(readonly response: HttpErrorResponse) {
    super(response.message);
    this.name = 'SilentHttpError';
    this.status = response.status;
  }
}

/**
 * Tắt toast lỗi cho lời gọi có `SKIP_ERROR_TOAST`.
 *
 * **Vì sao bọc lỗi chứ không sửa chỗ hiện toast:** toast bật trong `ExceptionHandler.handleError()`
 * (gọi từ `AppInterceptor`) — cả 2 file `[VENDORED]` của đối tác, cấm sửa tay. Handler đó chỉ toast
 * khi lỗi là `HttpErrorResponse`, nên ở đây đổi lỗi sang `SilentHttpError` (không phải
 * `HttpErrorResponse`) trước khi nó lên tới `AppInterceptor`.
 *
 * **401 để nguyên:** `AppInterceptor` cần thấy `HttpErrorResponse` 401 để chạy refresh-token;
 * handler vốn cũng không toast 401.
 *
 * ⚠ Thứ tự trong `app.config.ts`: phải đứng SAU `AppInterceptor` (gần backend hơn) để `catchError`
 * ở đây chạy trước. Đứng trước thì toast đã hiện xong.
 */
export function SilentErrorInterceptor(req: HttpRequest<unknown>, next: HttpHandlerFn): Observable<HttpEvent<unknown>> {
  if (!req.context.get(SKIP_ERROR_TOAST)) {
    return next(req);
  }

  return next(req).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status === 401) {
        return throwError(() => error);
      }
      return throwError(() => new SilentHttpError(error));
    }),
  );
}
