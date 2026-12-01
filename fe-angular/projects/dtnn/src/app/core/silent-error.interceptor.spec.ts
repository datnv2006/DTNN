import {
  HttpContext,
  HttpErrorResponse,
  HttpRequest,
  type HttpEvent,
  type HttpHandlerFn,
} from '@angular/common/http';
import { firstValueFrom, throwError, type Observable } from 'rxjs';
import { SilentErrorInterceptor, SilentHttpError, SKIP_ERROR_TOAST } from './silent-error.interceptor';

/**
 * `ExceptionHandler` (VENDORED) chỉ toast khi lỗi là `HttpErrorResponse`. Interceptor này phải đổi
 * lỗi sang `SilentHttpError` cho request có cờ, và KHÔNG được đụng tới 401 (refresh-token).
 */
describe('SilentErrorInterceptor', () => {
  const run = async (error: unknown, silent: boolean): Promise<unknown> => {
    const req = new HttpRequest('GET', '/notify/api/inbox/unread-count', {
      context: new HttpContext().set(SKIP_ERROR_TOAST, silent),
    });
    const next: HttpHandlerFn = () => throwError(() => error) as Observable<HttpEvent<unknown>>;
    try {
      await firstValueFrom(SilentErrorInterceptor(req, next));
    } catch (e) {
      return e;
    }
    throw new Error('đáng lẽ phải ném lỗi');
  };

  it('request có cờ: lỗi 500 thành SilentHttpError, giữ status + bản gốc', async () => {
    const original = new HttpErrorResponse({ status: 500 });
    const caught = await run(original, true);

    expect(caught instanceof HttpErrorResponse).toBeFalse();
    expect(caught instanceof SilentHttpError).toBeTrue();
    expect((caught as SilentHttpError).status).toBe(500);
    expect((caught as SilentHttpError).response).toBe(original);
  });

  it('request có cờ: 401 để nguyên cho AppInterceptor refresh-token', async () => {
    const original = new HttpErrorResponse({ status: 401 });
    expect(await run(original, true)).toBe(original);
  });

  it('request không có cờ: để nguyên, vẫn toast như cũ', async () => {
    const original = new HttpErrorResponse({ status: 500 });
    expect(await run(original, false)).toBe(original);
  });
});
