import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiLog } from '@core/api.log.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { AUDIT_LOG_REQUEST_ID, AUDIT_LOG_TIE_BREAK_SORT } from '../constants/audit-log.const';
import type { AuditLogDetail, AuditLogPageResponse, AuditLogSearchParams } from '../dto/audit-log.dto';

/** Trim + gộp khoảng trắng; rỗng -> undefined để không gửi điều kiện lọc trống lên backend. */
const norm = (v?: string | null): string | undefined => {
  const s = (v ?? '').trim().replace(/\s+/g, ' ');
  return s.length ? s : undefined;
};

/**
 * Backend `AuditLogFilterRequest.fromDate/toDate` là `LocalDateTime` → phải gửi `yyyy-MM-ddTHH:mm:ss`.
 * Gửi trần `yyyy-MM-dd` (giá trị của `<input type="date">`) là Jackson từ chối cả request:
 * "Text '2026-09-21' could not be parsed at index 10".
 *
 * Mốc "đến ngày" lấy CUỐI ngày — backend lọc `lte`, lấy 00:00:00 là mất trọn ngày cuối.
 */
const withTime = (d: string | undefined, time: string): string | undefined => {
  if (!d) {
    return undefined;
  }
  return d.includes('T') ? d : `${d}T${time}`;
};
const toStartOfDay = (d?: string): string | undefined => withTime(d, '00:00:00');
const toEndOfDay = (d?: string): string | undefined => withTime(d, '23:59:59');

/**
 * Tầng HTTP thuần — KHÔNG `subscribe` ở đây (Rule §3), facade mới subscribe.
 * Cũng KHÔNG inject `HttpClient` trực tiếp (Rule §6): đi qua `AppHttpApiService` để được
 * interceptor gắn Bearer + bật/tắt LoadingService theo REQUEST_ID.
 */
@Injectable()
export class AuditLogService {
  private readonly http = inject(AppHttpApiService);

  search(params: AuditLogSearchParams): Observable<AuditLogPageResponse> {
    const body = {
      filter: {
        // Backend uppercase 2 field này rồi so khớp CHÍNH XÁC (AuditLogQueryServiceImpl).
        tableName: norm(params.tableName),
        action: norm(params.action),
        // userId khớp regex ignore-case ở backend nên không cần đổi hoa/thường.
        userId: norm(params.userId),
        rowId: norm(params.rowId),
        // Mã app khớp chính xác ở backend — giữ nguyên, không đổi hoa/thường.
        appCode: norm(params.appCode),
        fromDate: toStartOfDay(params.fromDate),
        toDate: toEndOfDay(params.toDate),
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        { field: params.sortField || 'actionDate', direction: (params.sortDirection || 'DESC').toUpperCase() },
        { field: AUDIT_LOG_TIE_BREAK_SORT.field, direction: AUDIT_LOG_TIE_BREAK_SORT.direction },
      ],
    };
    return this.http.post<AuditLogPageResponse, typeof body>(null, body, apiLog.auditLog.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUDIT_LOG_REQUEST_ID.SEARCH),
    });
  }

  /** `{id}` là `table_log._id`. Path param truyền qua opts dạng khoá trần. */
  getDetail(id: string): Observable<AuditLogDetail> {
    return this.http.get<AuditLogDetail>(null, apiLog.auditLog.detail, {
      id,
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUDIT_LOG_REQUEST_ID.DETAIL),
    });
  }
}
