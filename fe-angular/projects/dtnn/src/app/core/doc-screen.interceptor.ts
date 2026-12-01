/**
 * Gắn mã màn soạn văn bản vào request khi đang ở màn đó — BE bỏ cờ "chỉ xem" (`readOnlyRecord`) của loại chứng từ soạn
 * tại màn này: QĐ nhập hàng chỉ xem ở màn Quyết định/công văn nhập hàng nhưng soạn, trình ký, duyệt ở Quản lý văn bản.
 */
import type { HttpEvent, HttpHandlerFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import type { Observable } from 'rxjs';

/** Khớp `DocTypePolicyServiceImpl.SCREEN_HEADER` phía BE. */
export const DOC_SCREEN_HEADER = 'X-Doc-Screen';

/** Tiền tố route → mã màn (khớp `doc-policy.editing-screens` phía BE). */
const EDITING_SCREENS: ReadonlyArray<readonly [string, string]> = [['/document-management', 'DOCUMENT_MANAGEMENT']];

export function DocScreenInterceptor(req: HttpRequest<unknown>, next: HttpHandlerFn): Observable<HttpEvent<unknown>> {
  const url = inject(Router).url;
  const screen = EDITING_SCREENS.find(([prefix]) => url === prefix || url.startsWith(`${prefix}/`))?.[1];
  return next(screen ? req.clone({ setHeaders: { [DOC_SCREEN_HEADER]: screen } }) : req);
}
