import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiLog } from '@core/api.log.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import {
  AUDIT_CLIENT_APP_DEFAULT_SORT,
  AUDIT_CLIENT_APP_REQUEST_ID,
  AUDIT_CLIENT_APP_TIE_BREAK_SORT,
} from '../constants/audit-client-app.const';
import type {
  AuditClientApp,
  AuditClientAppPageResponse,
  AuditClientAppSearchParams,
  AuditClientAppWrite,
} from '../dto/audit-client-app.dto';

/** Trim + gộp khoảng trắng; rỗng -> undefined để không gửi điều kiện lọc trống lên backend. */
const norm = (v?: string | null): string | undefined => {
  const s = (v ?? '').trim().replace(/\s+/g, ' ');
  return s.length ? s : undefined;
};

const ctx = (id: string): HttpContext => new HttpContext().set(HttpApiService.REQUEST_ID, id);

/**
 * Tầng HTTP thuần — KHÔNG `subscribe` ở đây (Rule §3). Đi qua `AppHttpApiService` (Rule §6).
 *
 * `providedIn: 'root'` BẮT BUỘC: dialog Thêm/Sửa inject service này mà `CommonDialogService` tạo dialog
 * từ injector GỐC — chỉ khai ở route là popup trắng (NG0201). Màn Lịch sử thay đổi cũng dùng `list()`.
 */
@Injectable({ providedIn: 'root' })
export class AuditClientAppService {
  private readonly http = inject(AppHttpApiService);

  search(params: AuditClientAppSearchParams): Observable<AuditClientAppPageResponse> {
    const body = {
      filter: {
        keyword: norm(params.keyword),
        status: params.status ?? undefined,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || AUDIT_CLIENT_APP_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || AUDIT_CLIENT_APP_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
        { ...AUDIT_CLIENT_APP_TIE_BREAK_SORT },
      ],
    };
    return this.http.post<AuditClientAppPageResponse, typeof body>(null, body, apiLog.auditClientApp.search, {
      context: ctx(AUDIT_CLIENT_APP_REQUEST_ID.SEARCH),
    });
  }

  /** TOÀN BỘ app (kể cả ngừng dùng), đã sort theo appCode — cho dropdown lọc + tra tên app. */
  list(): Observable<AuditClientApp[]> {
    return this.http.get<AuditClientApp[]>(null, apiLog.auditClientApp.list, {
      context: ctx(AUDIT_CLIENT_APP_REQUEST_ID.LIST),
    });
  }

  getById(id: number): Observable<AuditClientApp> {
    return this.http.get<AuditClientApp>(null, apiLog.auditClientApp.detail, {
      id,
      context: ctx(AUDIT_CLIENT_APP_REQUEST_ID.DETAIL),
    });
  }

  create(dto: AuditClientAppWrite): Observable<AuditClientApp> {
    return this.http.post<AuditClientApp, AuditClientAppWrite>(null, dto, apiLog.auditClientApp.create, {
      context: ctx(AUDIT_CLIENT_APP_REQUEST_ID.SAVE),
    });
  }

  update(id: number, dto: AuditClientAppWrite): Observable<AuditClientApp> {
    return this.http.put<AuditClientApp, AuditClientAppWrite>(null, dto, apiLog.auditClientApp.update, {
      id,
      context: ctx(AUDIT_CLIENT_APP_REQUEST_ID.SAVE),
    });
  }

  /** Xoá mềm (`STATUS=0`). `data` backend trả là câu thông báo thành công. */
  delete(id: number): Observable<string> {
    return this.http.delete<string>(null, apiLog.auditClientApp.delete, {
      id,
      context: ctx(AUDIT_CLIENT_APP_REQUEST_ID.DELETE),
    });
  }
}
