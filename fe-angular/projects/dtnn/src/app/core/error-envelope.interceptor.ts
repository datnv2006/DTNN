import { HttpErrorResponse, HttpEvent, HttpHandlerFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { catchError, from, switchMap, throwError, type Observable } from 'rxjs';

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
 *
 * Request tải file (`responseType: 'blob'` — Xem/Xuất báo cáo…) nhận body lỗi dưới dạng **Blob**, không phải object:
 * phải đọc text + parse JSON trước, nếu không câu nghiệp vụ (vd "Vui lòng nhập Từ ngày và Đến ngày.") bị thay bằng
 * "Http failure response … 400 OK".
 */
export function ErrorEnvelopeInterceptor(
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
): Observable<HttpEvent<unknown>> {
  const translate = inject(TranslateService);

  return next(req).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse)) {
        return throwError(() => error);
      }
      if (isJsonBlob(error.error)) {
        return from(error.error.text()).pipe(
          switchMap((text) => throwError(() => withMessage(error, parseJson(text), req.url, translate))),
        );
      }
      return throwError(() => withMessage(error, error.error, req.url, translate));
    }),
  );
}

export const FILE_UPLOAD_FAILED_MESSAGE = 'Không tải được tệp lên. Vui lòng thử lại hoặc liên hệ quản trị hệ thống.';

/** `POST …/file/upload(s)` lỗi máy chủ, hoặc thông điệp mang dấu vết kho lưu trữ (putAutoStream, Ceph RGW, MinIO, S3). */
export function isStorageUploadFailure(requestUrl: string, status: number, message: string | undefined): boolean {
  if (!/\/file\/uploads?(?:[/?#]|$)/i.test(requestUrl)) {
    return false;
  }
  return status >= 500 || /putAuto|stream upload failed|ceph|minio|\bs3\b/i.test(message ?? '');
}

/** Body lỗi của request `responseType: 'blob'` — backend trả JSON (`application/json`, `application/problem+json`). */
function isJsonBlob(body: unknown): body is Blob {
  return body instanceof Blob && (!body.type || body.type.includes('json'));
}

function parseJson(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

/** Chuẩn hóa lỗi envelope và dịch lỗi trùng mã từ các API cấu hình báo cáo. */
function withMessage(
  error: HttpErrorResponse,
  rawBody: unknown,
  requestUrl: string,
  translate: TranslateService,
): HttpErrorResponse {
  const body = rawBody as Record<string, unknown> | null | undefined;
  const message = [body?.['message'], body?.['detail'], body?.['title']].find(
    (value): value is string => typeof value === 'string',
  );
  // Lỗi kho lưu trữ khi tải tệp (Ceph/MinIO/S3): không lộ thông tin kỹ thuật (khóa đối tượng, tên SDK) ra toast.
  if (isStorageUploadFailure(requestUrl, error.status, message)) {
    return new HttpErrorResponse({
      error: { ...body, message: FILE_UPLOAD_FAILED_MESSAGE },
      status: error.status,
      statusText: error.statusText,
      url: error.url ?? undefined,
      headers: error.headers,
    });
  }
  const businessValidationKey = getBusinessValidationTranslationKey(requestUrl, body);
  if (businessValidationKey) {
    return new HttpErrorResponse({
      error: { ...body, message: translate.instant(businessValidationKey) },
      status: error.status,
      statusText: error.statusText,
      url: error.url ?? undefined,
      headers: error.headers,
    });
  }

  const duplicateCodeKey = message ? getDuplicateCodeTranslationKey(requestUrl, message) : undefined;

  if (duplicateCodeKey) {
    return new HttpErrorResponse({
      error: { ...body, message: translate.instant(duplicateCodeKey) },
      status: error.status,
      statusText: error.statusText,
      url: error.url ?? undefined,
      headers: error.headers,
    });
  }

  // Không phải envelope lỗi chuẩn (vd lỗi mạng, HTML từ proxy) -> để nguyên.
  if (typeof message !== 'string' || body?.['message'] !== undefined) {
    return error;
  }

  return new HttpErrorResponse({
    // Giữ nguyên các trường chuẩn (code, traceId, errors) để màn nào cần thì vẫn đọc được;
    // chỉ THÊM `message` cho lớp xử lý của đối tác.
    error: { ...body, message },
    status: error.status,
    statusText: error.statusText,
    url: error.url ?? undefined,
    headers: error.headers,
  });
}

function getBusinessValidationTranslationKey(
  requestUrl: string,
  body: Record<string, unknown> | null | undefined,
): string | undefined {
  if (body?.['code'] !== 'BUSINESS_VALIDATION_FAILED' || typeof body['detail'] !== 'string') {
    return undefined;
  }

  const match = /\/report-(connection|api|group)\/(?:update|delete)(?:[/?#]|$)/i.exec(requestUrl);
  if (!match) {
    return undefined;
  }

  const resource = match[1].toLowerCase();
  const detail = body['detail'];
  const validationKeys: Record<string, [RegExp, string][]> = {
    connection: [
      [/connection is still used by a report/i, 'reportConnection.validation.inUseByReport'],
      [/connection is still used by an api source/i, 'reportConnection.validation.inUseByApi'],
    ],
    api: [
      [/api source is still used by a report parameter/i, 'reportApi.validation.inUseByParameter'],
    ],
    group: [
      [/group is still used by a report/i, 'reportGroup.validation.inUseByReport'],
      [/group still has child groups/i, 'reportGroup.validation.hasChildren'],
    ],
  };

  return validationKeys[resource]?.find(([pattern]) => pattern.test(detail))?.[1];
}

function getDuplicateCodeTranslationKey(requestUrl: string, message: string): string | undefined {
  if (!/(?:duplicate|already\s+exist|unique constraint|must be unique|code.{0,30}exist|exist.{0,30}code)/i.test(message)) {
    return undefined;
  }

  const api = /\/report-(connection|api|group|config)\/(?:create|update)(?:[/?#]|$)/i.exec(requestUrl)?.[1];
  if (!api) {
    return undefined;
  }

  const translationKeys: Record<string, string> = {
    connection: 'reportConnection.message.codeDuplicate',
    api: 'reportApi.message.codeDuplicate',
    group: 'reportGroup.message.codeDuplicate',
    config: 'reportConfig.message.codeDuplicate',
  };
  return translationKeys[api.toLowerCase()];
}
