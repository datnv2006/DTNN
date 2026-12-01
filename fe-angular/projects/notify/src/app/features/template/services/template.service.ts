import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiNotify, NOTIFY_AP_DOMAIN_TYPE } from '@core/api.notify.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { TEMPLATE_DEFAULT_SORT, TEMPLATE_REQUEST_ID } from '../constants/template.const';
import type {
  ApDomainOption,
  NtfTemplate,
  TemplatePageResponse,
  TemplatePreviewRequest,
  TemplatePreviewResponse,
  TemplateSearchParams,
} from '../dto/template.dto';

export type NotifyApDomainType = (typeof NOTIFY_AP_DOMAIN_TYPE)[keyof typeof NOTIFY_AP_DOMAIN_TYPE];

/** Trim + gộp khoảng trắng; rỗng -> undefined để không gửi điều kiện lọc trống lên backend. */
const norm = (v?: string | null): string | undefined => {
  const s = (v ?? '').trim().replace(/\s+/g, ' ');
  return s.length ? s : undefined;
};

/**
 * Tầng HTTP thuần — KHÔNG `subscribe` ở đây (Rule §3), facade mới subscribe.
 * KHÔNG inject `HttpClient` trực tiếp (Rule §6): đi qua `AppHttpApiService` để được interceptor
 * gắn Bearer + bật/tắt LoadingService theo REQUEST_ID.
 *
 * `providedIn: 'root'` BẮT BUỘC dù route đã khai trong `providers`: `TemplateFormDialogComponent`
 * inject service này, mà `CommonDialogService` (root) tạo dialog từ injector GỐC — chỉ khai ở route
 * là dialog nổ NG0201 lúc khởi tạo, popup mở ra trắng trơn. Cùng khuôn `ApDomainService` của dtnn.
 */
@Injectable({ providedIn: 'root' })
export class TemplateService {
  private readonly http = inject(AppHttpApiService);

  search(params: TemplateSearchParams): Observable<TemplatePageResponse> {
    const body = {
      filter: {
        keyword: norm(params.keyword),
        // 4 mã danh mục: backend uppercase rồi so khớp CHÍNH XÁC (NtfTemplateSpecification).
        orgUnitCode: norm(params.orgUnitCode),
        moduleCode: norm(params.moduleCode),
        channelCode: norm(params.channelCode),
        eventCode: norm(params.eventCode),
        status: params.status,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || TEMPLATE_DEFAULT_SORT.field,
          direction: (params.sortDirection || TEMPLATE_DEFAULT_SORT.direction).toUpperCase(),
        },
        // Tie-break: Oracle DATE chỉ tới giây -> thiếu dòng này là lật trang trùng/bỏ dòng.
        { field: 'id', direction: 'DESC' },
      ],
    };
    return this.http.post<TemplatePageResponse, typeof body>(null, body, apiNotify.template.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, TEMPLATE_REQUEST_ID.SEARCH),
    });
  }

  getById(id: number): Observable<NtfTemplate> {
    return this.http.get<NtfTemplate>(null, apiNotify.template.detail, {
      id,
      context: new HttpContext().set(HttpApiService.REQUEST_ID, TEMPLATE_REQUEST_ID.DETAIL),
    });
  }

  create(dto: Partial<NtfTemplate>): Observable<NtfTemplate> {
    return this.http.post<NtfTemplate, Partial<NtfTemplate>>(null, dto, apiNotify.template.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, TEMPLATE_REQUEST_ID.SAVE),
    });
  }

  update(id: number, dto: Partial<NtfTemplate>): Observable<NtfTemplate> {
    return this.http.put<NtfTemplate, Partial<NtfTemplate>>(null, dto, apiNotify.template.update, {
      id,
      context: new HttpContext().set(HttpApiService.REQUEST_ID, TEMPLATE_REQUEST_ID.SAVE),
    });
  }

  /** Soft delete — backend đặt `STATUS=0`, dòng vẫn còn trong danh sách với badge trạng thái. */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiNotify.template.delete, {
      id,
      context: new HttpContext().set(HttpApiService.REQUEST_ID, TEMPLATE_REQUEST_ID.DELETE),
    });
  }

  /**
   * Xem trước. REQUEST_ID cố ý dùng khoá "silent" — hàm này gọi liên tục khi người dùng gõ
   * (debounce 500ms), bật BlockUI là nhấp nháy cả trang.
   */
  preview(req: TemplatePreviewRequest): Observable<TemplatePreviewResponse> {
    return this.http.post<TemplatePreviewResponse, TemplatePreviewRequest>(
      null,
      req,
      apiNotify.template.preview,
      { context: new HttpContext().set(HttpApiService.REQUEST_ID, TEMPLATE_REQUEST_ID.PREVIEW) },
    );
  }

  /**
   * Đổ dropdown từ `AP_DOMAIN` của **category-service** — context path `/category/api` KHÁC
   * `/notify/api`, đã khai riêng ở `proxy.notify.json` và `nginx.conf`. Thiếu khai là dropdown
   * rỗng mà không có lỗi nào (call rơi vào SPA fallback, nhận `index.html` với HTTP 200).
   */
  loadApDomain(type: NotifyApDomainType): Observable<ApDomainOption[]> {
    return this.http.get<ApDomainOption[]>(null, apiNotify.apDomain.byTypeActive, {
      type,
      context: new HttpContext().set(HttpApiService.REQUEST_ID, TEMPLATE_REQUEST_ID.DETAIL),
    });
  }
}
