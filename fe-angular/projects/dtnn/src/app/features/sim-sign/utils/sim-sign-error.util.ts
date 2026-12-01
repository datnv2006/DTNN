import { HttpErrorResponse } from '@angular/common/http';
import { SilentHttpError } from '@core/silent-error.interceptor';

/** Lỗi HTTP gốc, kể cả khi `SilentErrorInterceptor` đã bọc thành `SilentHttpError`. */
export function toHttpError(e: unknown): HttpErrorResponse | null {
  if (e instanceof HttpErrorResponse) {
    return e;
  }
  return e instanceof SilentHttpError ? e.response : null;
}

/** Thông điệp an toàn để hiện cho người dùng (ĐT §6.2 `thongDiep`): `detail` của problem+json. */
export function simErrorMessage(e: unknown): string {
  const http = toHttpError(e);
  if (http) {
    const body = http.error as { detail?: unknown } | null;
    if (typeof body?.detail === 'string' && body.detail) {
      return body.detail;
    }
    // Lỗi của chính BE (403/409/400 ở endpoint tạo giao dịch) đi theo envelope chuẩn, không phải problem+json.
    const envelope = http.error as { message?: unknown } | null;
    if (typeof envelope?.message === 'string' && envelope.message) {
      return envelope.message;
    }
    if (http.status === 0) {
      return 'Không kết nối được máy chủ, vui lòng thử lại.';
    }
    if (http.status === 401) {
      // 401 sau khi đã làm mới token (AppInterceptor không đăng xuất cho API ký số) = lỗi cấu hình phía ký số.
      return 'Dịch vụ ký số từ chối xác thực. Vui lòng liên hệ quản trị hệ thống.';
    }
  }
  return 'Có lỗi xảy ra, vui lòng thử lại.';
}

/** `errorCode` của problem+json (vd `SIGN_ALREADY_PENDING`), không có thì `null`. */
export function simErrorCode(e: unknown): string | null {
  const body = toHttpError(e)?.error as { errorCode?: unknown } | null | undefined;
  return typeof body?.errorCode === 'string' ? body.errorCode : null;
}
