import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiNotify, NOTIFY_AP_DOMAIN_TYPE } from '@core/api.notify.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { CLIENT_APP_DEFAULT_SORT, CLIENT_APP_REQUEST_ID } from '../constants/client-app.const';
import type {
  ApDomainOption,
  ClientAppPageResponse,
  ClientAppSearchParams,
  NtfClientApp,
  NtfClientAppWrite,
} from '../dto/client-app.dto';

/** Trim + gộp khoảng trắng; rỗng -> undefined để không gửi điều kiện lọc trống lên backend. */
const norm = (v?: string | null): string | undefined => {
  const s = (v ?? '').trim().replace(/\s+/g, ' ');
  return s.length ? s : undefined;
};

const ctx = (id: string): HttpContext => new HttpContext().set(HttpApiService.REQUEST_ID, id);

/**
 * Tầng HTTP thuần — KHÔNG `subscribe` ở đây (Rule §3). Đi qua `AppHttpApiService` (Rule §6).
 *
 * `providedIn: 'root'` BẮT BUỘC: dialog inject service này mà `CommonDialogService` tạo dialog từ
 * injector GỐC — chỉ khai ở route là popup trắng (NG0201). Cùng khuôn `TemplateService`.
 */
@Injectable({ providedIn: 'root' })
export class ClientAppService {
  private readonly http = inject(AppHttpApiService);

  search(params: ClientAppSearchParams): Observable<ClientAppPageResponse> {
    const body = {
      filter: {
        keyword: norm(params.keyword),
        channelCode: norm(params.channelCode),
        moduleCode: norm(params.moduleCode),
        status: params.status,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || CLIENT_APP_DEFAULT_SORT.field,
          direction: (params.sortDirection || CLIENT_APP_DEFAULT_SORT.direction).toUpperCase(),
        },
        // Tie-break: Oracle DATE chỉ tới giây -> thiếu dòng này là lật trang trùng/bỏ dòng.
        { field: 'id', direction: 'DESC' },
      ],
    };
    return this.http.post<ClientAppPageResponse, typeof body>(null, body, apiNotify.clientApp.search, {
      context: ctx(CLIENT_APP_REQUEST_ID.SEARCH),
    });
  }

  getById(id: number): Observable<NtfClientApp> {
    return this.http.get<NtfClientApp>(null, apiNotify.clientApp.detail, {
      id,
      context: ctx(CLIENT_APP_REQUEST_ID.DETAIL),
    });
  }

  create(dto: NtfClientAppWrite): Observable<NtfClientApp> {
    return this.http.post<NtfClientApp, NtfClientAppWrite>(null, dto, apiNotify.clientApp.create, {
      context: ctx(CLIENT_APP_REQUEST_ID.SAVE),
    });
  }

  update(id: number, dto: NtfClientAppWrite): Observable<NtfClientApp> {
    return this.http.put<NtfClientApp, NtfClientAppWrite>(null, dto, apiNotify.clientApp.update, {
      id,
      context: ctx(CLIENT_APP_REQUEST_ID.SAVE),
    });
  }

  /** Soft delete — backend đặt `STATUS=0`. */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiNotify.clientApp.delete, {
      id,
      context: ctx(CLIENT_APP_REQUEST_ID.DELETE),
    });
  }

  /** Phân hệ: `AP_DOMAIN` TYPE=`NOTIFY_MODULE` của category-service (cùng nguồn form template). */
  loadModules(): Observable<ApDomainOption[]> {
    return this.http.get<ApDomainOption[]>(null, apiNotify.apDomain.byTypeActive, {
      type: NOTIFY_AP_DOMAIN_TYPE.MODULE,
      context: ctx(CLIENT_APP_REQUEST_ID.DETAIL),
    });
  }
}
