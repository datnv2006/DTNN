import { HttpErrorResponse } from '@angular/common/http';
import { SilentHttpError } from '@core/silent-error.interceptor';
import { backendErrorMessage } from './backend-error-message.util';

describe('backendErrorMessage', () => {
  const http = (error: unknown) => new HttpErrorResponse({ status: 400, error });

  it('ưu tiên detail của BE (kể cả khi bị SilentErrorInterceptor bọc)', () => {
    const detail = 'Hình thức ký/duyệt không được phép cho chứng từ này.';
    expect(backendErrorMessage(http({ code: 'APPROVAL_METHOD_NOT_ALLOWED', detail }))).toBe(detail);
    expect(backendErrorMessage(new SilentHttpError(http({ detail })))).toBe(detail);
  });

  it('không có detail ⇒ message; không có gì ⇒ câu chung', () => {
    expect(backendErrorMessage(http({ message: 'm' }))).toBe('m');
    expect(backendErrorMessage(new Error('x'))).toBe('Có lỗi xảy ra, vui lòng thử lại.');
  });
});
