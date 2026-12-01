import { HttpContextToken, HttpEvent, HttpHandlerFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { finalize, type Observable } from 'rxjs';
import { GlobalLoadingService } from '@core/services/global-loading.service';

/** Method làm đổi dữ liệu -> overlay chặn. Còn lại -> thanh progress không chặn. */
const WRITE_METHODS: ReadonlySet<string> = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

/**
 * Đặt `true` trên `HttpContext` của lời gọi chạy NGẦM (poll, SSE, hộp thư thông báo) để KHÔNG bật
 * cả overlay lẫn thanh progress. Các lời gọi này là `POST` nhưng không phải thao tác của người dùng:
 * để overlay chặn là cứ mỗi lần poll/kết nối lại SSE thì cả trang bị khoá một nhịp.
 */
export const SKIP_GLOBAL_LOADING = new HttpContextToken<boolean>(() => false);

/**
 * Chép từ app dtnn (`projects/dtnn/src/app/...`, commit b4ee2f52) — sửa thì sửa CẢ HAI nơi.
 *
 * Bật loading toàn cục cho MỌI lời gọi HTTP, tắt khi có response (kể cả lỗi).
 *
 * **Vì sao là interceptor riêng chứ không sửa `app-interceptor.ts`:** file đó `[VENDORED]` của đối
 * tác, `Rule/frontend-angular.md` §0 cấm sửa tay — copy đè bản base mới là mất. Nó *có* gọi
 * `LoadingService.setLoading()` sẵn nhưng không ai render state đó (`<cdtnn-loading>` của thư viện
 * chưa bao giờ được gắn vào template), nên coi như chưa có gì; xem thêm `GlobalLoadingService`.
 *
 * ⚠ Thứ tự khai trong `app.config.ts` là bắt buộc: interceptor này đứng **ĐẦU** chuỗi.
 * Đứng đầu = xa backend nhất, nên `next(req)` của nó bọc trọn cả nhánh refresh-token trong
 * `AppInterceptor` (401 -> lấy token mới -> bắn lại request). Loading vì thế chạy liên tục qua cả
 * lượt retry thay vì tắt rồi bật lại, và bộ đếm không lệch. Đặt sau `AppInterceptor` thì lượt retry
 * nằm ngoài tầm, loading tắt sớm trong khi request thật vẫn đang bay.
 *
 * Bản dịch i18n KHÔNG lọt vào đây: `CustomHttpLoader` tải qua `HttpBackend`, đi thẳng xuống backend
 * và bỏ qua toàn bộ chuỗi interceptor.
 */
export function GlobalLoadingInterceptor(
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
): Observable<HttpEvent<unknown>> {
  if (req.context.get(SKIP_GLOBAL_LOADING)) {
    return next(req);
  }

  const loading = inject(GlobalLoadingService);
  const isWrite = WRITE_METHODS.has(req.method.toUpperCase());

  loading.start(isWrite);

  // `finalize` chạy ở MỌI đường ra — response về, lỗi ném ra, hoặc component huỷ giữa chừng
  // (`takeUntilDestroyed` / `switchMap` bỏ lượt cũ). Dùng `tap` thì nhánh huỷ không chạy, loading treo.
  return next(req).pipe(finalize(() => loading.stop(isWrite)));
}
