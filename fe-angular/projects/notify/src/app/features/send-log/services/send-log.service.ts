import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiNotify } from '@core/api.notify.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { SEND_LOG_DEFAULT_SORT, SEND_LOG_REQUEST_ID } from '../constants/send-log.const';
import type { NotifySendLog, SendLogPageResponse, SendLogSearchParams } from '../dto/send-log.dto';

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
export class SendLogService {
  private readonly http = inject(AppHttpApiService);

  search(params: SendLogSearchParams): Observable<SendLogPageResponse> {
    const body = {
      filter: {
        eventCode: norm(params.eventCode),
        orgUnitCode: norm(params.orgUnitCode),
        moduleCode: norm(params.moduleCode),
        channelCode: norm(params.channelCode),
        // Backend khớp CHÍNH XÁC cho `recipient` (không phải tìm chứa) -> KHÔNG đổi hoa/thường.
        recipient: norm(params.recipient),
        status: norm(params.status),
        // `false` cũng phải bỏ đi, không gửi lên: backend coi non-null là CÓ lọc, gửi `false` là
        // yêu cầu "chỉ lấy lượt KHÔNG lỗi" — khác hẳn ý "không lọc theo lỗi".
        errorOnly: params.errorOnly === true ? true : undefined,
        correlationId: norm(params.correlationId),
        requestId: norm(params.requestId),
        keyword: norm(params.keyword),
        createdFrom: params.createdFrom,
        createdTo: params.createdTo,
      },
      pagination: { page: params.page, size: params.pageSize },
      // Backend TỰ thêm tie-break `_id` và tự BỎ field không index — không gửi tie-break từ đây
      // (gửi `_id` lên sẽ bị lọc mất vì nó không nằm trong SORTABLE_FIELDS).
      sorts: [
        {
          field: params.sortField || SEND_LOG_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || SEND_LOG_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
      ],
    };
    return this.http.post<SendLogPageResponse, typeof body>(null, body, apiNotify.sendLog.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, SEND_LOG_REQUEST_ID.SEARCH),
    });
  }

  /** Gửi lại NGAY một lượt FAILED; backend trả dòng log đã cập nhật (attemptCount+1, trạng thái mới). */
  resend(id: string): Observable<NotifySendLog> {
    return this.http.post<NotifySendLog, Record<string, never>>(null, {}, apiNotify.sendLog.resend(id), {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, SEND_LOG_REQUEST_ID.RESEND),
    });
  }
}
