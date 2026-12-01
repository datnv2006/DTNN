import { HttpErrorResponse, HttpEvent, HttpHandlerFn, HttpRequest } from '@angular/common/http';
import { catchError, throwError, type Observable } from 'rxjs';

/**
 * Chuẩn hoá body lỗi của backend về dạng mà `exception-handler.ts` đọc được.
 *
 * **Vì sao phải có lớp này:** từ 2026-08-27 backend trả lỗi theo chuẩn liên danh —
 * `{ title, status, detail, code, traceId, errors[] }`, KHÔNG còn trường `message`. Trong khi
 * `ExceptionHandler.handleError()` đọc `error.error?.message`, nên toast sẽ hiện nhầm sang
 * `error.message` (chuỗi kỹ thuật kiểu *"Http failure response for ..."*).
 *
 * `exception-handler.ts` và `app-interceptor.ts` đều là file `[VENDORED]` của đối tác — theo
 * `Rule/frontend-angular.md` §0 thì **cấm sửa tay**, vì bản base mới copy đè là mất. Nên thay vì
 * sửa, ta chèn interceptor này vào **phía trong** `AppInterceptor` để nắn body trước khi nó tới tay
 * handler của đối tác.
 *
 * ⚠ Thứ tự khai trong `app.config.ts` là bắt buộc: `withInterceptors([AppInterceptor, this])`.
 * Interceptor đứng SAU nằm gần backend hơn, nên `catchError` của nó chạy TRƯỚC — đúng thời điểm
 * cần nắn. Đảo thứ tự thì toast đã hiện xong rồi mới nắn, vô tác dụng.
 */
export function ErrorEnvelopeInterceptor(
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
): Observable<HttpEvent<unknown>> {
  return next(req).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse)) {
        return throwError(() => error);
      }

      const body = error.error as Record<string, unknown> | null | undefined;
      const detail = body?.['detail'] ?? body?.['title'];

      // Không phải envelope lỗi chuẩn (vd lỗi mạng, HTML từ proxy) -> để nguyên.
      if (typeof detail !== 'string' || body?.['message'] !== undefined) {
        return throwError(() => error);
      }

      return throwError(
        () =>
          new HttpErrorResponse({
            // Giữ nguyên các trường chuẩn (code, traceId, errors) để màn nào cần thì vẫn đọc được;
            // chỉ THÊM `message` cho lớp xử lý của đối tác.
            error: { ...body, message: detail },
            status: error.status,
            statusText: error.statusText,
            url: error.url ?? undefined,
            headers: error.headers,
          }),
      );
    }),
  );
}
