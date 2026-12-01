import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiLog } from '@core/api.log.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { HTTP_LOG_DEFAULT_SORT, HTTP_LOG_REQUEST_ID, HTTP_LOG_TIE_BREAK_SORT } from '../constants/http-log.const';
import type { HttpLogDetail, HttpLogPageResponse, HttpLogSearchParams } from '../dto/http-log.dto';

/** Trim + gộp khoảng trắng; rỗng -> undefined để không gửi điều kiện lọc trống lên backend. */
const norm = (v?: string | null): string | undefined => {
  const s = (v ?? '').trim().replace(/\s+/g, ' ');
  return s.length ? s : undefined;
};

/**
 * Tầng HTTP thuần — KHÔNG `subscribe` ở đây (Rule §3), facade mới subscribe.
 * KHÔNG inject `HttpClient` trực tiếp (Rule §6): đi qua `AppHttpApiService` để được interceptor
 * gắn Bearer + bật/tắt LoadingService theo REQUEST_ID.
 */
@Injectable()
export class HttpLogService {
  private readonly http = inject(AppHttpApiService);

  search(params: HttpLogSearchParams): Observable<HttpLogPageResponse> {
    const body = {
      filter: {
        origin: norm(params.origin),
        appName: norm(params.appName),
        host: norm(params.host),
        port: params.port,
        // Backend khớp CHỨA ignore-case cho `path` -> không đổi hoa/thường ở đây.
        path: norm(params.path),
        method: norm(params.method),
        status: params.status,
        // `false` cũng phải bỏ đi, không gửi lên: backend coi non-null là có lọc, gửi false là
        // yêu cầu "chỉ lấy lượt KHÔNG lỗi" — khác hẳn ý "không lọc theo lỗi".
        errorOnly: params.errorOnly === true ? true : undefined,
        requestId: norm(params.requestId),
        startedAtFrom: params.startedAtFrom,
        startedAtTo: params.startedAtTo,
        minDurationMs: params.minDurationMs,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || HTTP_LOG_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || HTTP_LOG_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
        { field: HTTP_LOG_TIE_BREAK_SORT.field, direction: HTTP_LOG_TIE_BREAK_SORT.direction },
      ],
    };
    return this.http.post<HttpLogPageResponse, typeof body>(null, body, apiLog.httpLog.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, HTTP_LOG_REQUEST_ID.SEARCH),
    });
  }

  /**
   * Chi tiết theo `id` (= `correlationId`). Chỉ API này trả headers + body.
   *
   * ⚠️ Nội dung trả về chứa header `Authorization` và body nghiệp vụ — route `/log/**` phải
   * được siết ở gateway, chỉ mở cho nhóm quản trị.
   */
  getDetail(id: string): Observable<HttpLogDetail> {
    return this.http.get<HttpLogDetail>(null, apiLog.httpLog.detail, {
      id,
      context: new HttpContext().set(HttpApiService.REQUEST_ID, HTTP_LOG_REQUEST_ID.DETAIL),
    });
  }
}
