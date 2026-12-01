import { HttpErrorResponse, HttpRequest, HttpResponse, type HttpEvent, type HttpHandlerFn } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { of, throwError, firstValueFrom, type Observable } from 'rxjs';
import { ErrorEnvelopeInterceptor, FILE_UPLOAD_FAILED_MESSAGE, isStorageUploadFailure } from './error-envelope.interceptor';

/**
 * Interceptor này gánh 21 chỗ đọc `err.error.message` ở 18 file component, cộng với
 * `exception-handler.ts` của đối tác (file [VENDORED], không sửa được).
 *
 * Backend đã bỏ trường `message` khỏi envelope lỗi. Nếu interceptor hỏng thì toàn bộ 21 chỗ đó
 * lặng lẽ hiện chuỗi kỹ thuật *"Http failure response for ..."* thay vì câu lỗi nghiệp vụ —
 * không có lỗi nào báo, chỉ người dùng thấy khó hiểu.
 */
describe('ErrorEnvelopeInterceptor', () => {
  const req = new HttpRequest('GET', '/category/api/ap-domain/search');

  // Từ 09/10 interceptor inject(TranslateService) để dịch lỗi trùng mã của API báo cáo ⇒ phải chạy trong injection
  // context (gọi trần là NG0203).
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [{ provide: TranslateService, useValue: { instant: (key: string) => key } }],
    });
  });

  const intercept = (next: HttpHandlerFn): Observable<HttpEvent<unknown>> =>
    TestBed.runInInjectionContext(() => ErrorEnvelopeInterceptor(req, next));

  const runWith = (error: unknown): Promise<HttpEvent<unknown>> => {
    const next: HttpHandlerFn = () => throwError(() => error) as Observable<HttpEvent<unknown>>;
    return firstValueFrom(intercept(next));
  };

  const catchError = async (error: unknown): Promise<HttpErrorResponse> => {
    try {
      await runWith(error);
      throw new Error('đáng lẽ phải ném lỗi');
    } catch (e) {
      return e as HttpErrorResponse;
    }
  };

  it('chép detail sang message để 21 chỗ đọc err.error.message vẫn chạy', async () => {
    const caught = await catchError(
      new HttpErrorResponse({
        status: 400,
        error: {
          title: 'Dữ liệu không hợp lệ',
          status: 400,
          detail: 'Mã danh mục đã tồn tại',
          code: 'DUPLICATE_KEY',
          traceId: 'abc-123',
        },
      }),
    );

    expect(caught.error.message).toBe('Mã danh mục đã tồn tại');
  });

  it('giữ nguyên code và traceId để màn nào cần vẫn đọc được', async () => {
    const caught = await catchError(
      new HttpErrorResponse({
        status: 409,
        error: { title: 'Trùng dữ liệu', status: 409, detail: 'Đã tồn tại', code: 'DUPLICATE_KEY', traceId: 'xyz-789' },
      }),
    );

    expect(caught.error.code).toBe('DUPLICATE_KEY');
    expect(caught.error.traceId).toBe('xyz-789');
    expect(caught.status).toBe(409);
  });

  it('không có detail thì lấy title', async () => {
    const caught = await catchError(
      new HttpErrorResponse({ status: 500, error: { title: 'Lỗi hệ thống', status: 500, code: 'INTERNAL_ERROR' } }),
    );

    expect(caught.error.message).toBe('Lỗi hệ thống');
  });

  it('body đã có message thì KHÔNG ghi đè — tránh phá API bên thứ ba', async () => {
    const caught = await catchError(
      new HttpErrorResponse({ status: 400, error: { message: 'thong bao goc', detail: 'khong duoc de len' } }),
    );

    expect(caught.error.message).toBe('thong bao goc');
  });

  it('lỗi mạng / body không phải envelope thì để nguyên', async () => {
    const caught = await catchError(new HttpErrorResponse({ status: 0, error: new ProgressEvent('error') }));

    expect(caught.status).toBe(0);
  });

  it('body lỗi dạng Blob (request responseType blob — Xem/Xuất báo cáo) vẫn lấy được câu nghiệp vụ', async () => {
    const body = { title: 'Validation failed', status: 400, detail: 'Vui lòng nhập Từ ngày và Đến ngày.', traceId: 't-1' };
    const caught = await catchError(
      new HttpErrorResponse({
        status: 400,
        error: new Blob([JSON.stringify(body)], { type: 'application/problem+json' }),
      }),
    );

    expect(caught.error.message).toBe('Vui lòng nhập Từ ngày và Đến ngày.');
    expect(caught.error.traceId).toBe('t-1');
    expect(caught.status).toBe(400);
  });

  it('Blob không phải JSON thì để nguyên lỗi gốc', async () => {
    const pdf = new Blob(['%PDF-1.4'], { type: 'application/pdf' });
    const caught = await catchError(new HttpErrorResponse({ status: 500, error: pdf }));

    expect(caught.error).toBe(pdf);
  });

  it('không phải HttpErrorResponse thì không đụng tới', async () => {
    const original = new TypeError('loi js thuong');
    const caught = await runWith(original).catch((e: unknown) => e);
    expect(caught).toBe(original);
  });

  it('request thành công đi qua không bị can thiệp', async () => {
    const ok = new HttpResponse({ status: 200, body: { data: { id: 1 } } });
    const next: HttpHandlerFn = () => of(ok) as Observable<HttpEvent<unknown>>;

    const result = await firstValueFrom(intercept(next));
    expect(result).toBe(ok);
  });
});

describe('isStorageUploadFailure — lỗi kho lưu trữ khi tải tệp', () => {
  it('upload lỗi máy chủ hoặc mang dấu vết Ceph/MinIO ⇒ thay bằng câu tiếng Việt', () => {
    expect(isStorageUploadFailure('/category/api/file/upload', 500, 'Ceph RGW putAutoStream failed: key=x.png')).toBeTrue();
    expect(isStorageUploadFailure('/category/api/file/uploads', 400, 'Stream upload failed for key=a')).toBeTrue();
    expect(FILE_UPLOAD_FAILED_MESSAGE).toContain('Không tải được tệp lên');
  });

  it('lỗi kiểm tra định dạng của upload, hoặc API khác ⇒ giữ nguyên', () => {
    expect(isStorageUploadFailure('/category/api/file/upload', 400, 'Định dạng tệp không được hỗ trợ.')).toBeFalse();
    expect(isStorageUploadFailure('/config-engine/api/doc/create', 500, 'putAutoStream')).toBeFalse();
  });
});
