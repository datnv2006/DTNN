import { toHttpError } from '@features/sim-sign/utils/sim-sign-error.util';

const GENERIC = 'Có lỗi xảy ra, vui lòng thử lại.';

/**
 * Thông điệp của BE cho lỗi HTTP: `detail` (khuôn lỗi chuẩn, vd APPROVAL_METHOD_NOT_ALLOWED / APPROVAL_METHOD_REQUIRED),
 * rồi `message`; không có thì câu chung. Chấp nhận cả lỗi đã bị `SilentErrorInterceptor` bọc.
 */
export function backendErrorMessage(err: unknown): string {
  const body = toHttpError(err)?.error as { detail?: unknown; message?: unknown } | null | undefined;
  for (const text of [body?.detail, body?.message]) {
    if (typeof text === 'string' && text.trim()) {
      return text;
    }
  }
  return GENERIC;
}
