import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable } from 'rxjs';
import { DesignTemplatePayload, ReportOption } from '../../shared/dto/report-shared.dto';
import { REPORT_CONFIG_DEFAULT_SORT, REPORT_CONFIG_REQUEST_ID } from '../constants/report-management.const';
import {
  ReportConfig,
  ReportConfigHistory,
  ReportConfigPageResponse,
  ReportConfigRequest,
  ReportConfigSearchParams,
} from '../dto/report-config.dto';

const trim = (value?: string | null): string | undefined => {
  const trimmed = value?.trim();
  return trimmed || undefined;
};

/** `providedIn: 'root'` — màn Xem/Xuất báo cáo cũng dùng `getOptions()` để dựng danh mục. */
@Injectable({ providedIn: 'root' })
export class ReportConfigService {
  private readonly http = inject(AppHttpApiService);

  search(params: ReportConfigSearchParams): Observable<ReportConfigPageResponse> {
    const body = {
      filter: {
        code: trim(params.code),
        name: trim(params.name),
        reportGroupId: params.reportGroupId ?? undefined,
        reportConnectionId: params.reportConnectionId ?? undefined,
        status: params.status ?? undefined,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || REPORT_CONFIG_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || REPORT_CONFIG_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
      ],
    };
    return this.http.post<ReportConfigPageResponse, typeof body>(null, body, apiDtnn.reportConfig.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_CONFIG_REQUEST_ID.SEARCH),
    });
  }

  /** Chi tiết KÈM nội dung .jrxml (đọc từ kho lưu trữ) — payload có thể vài trăm KB. */
  getDetail(id: number): Observable<ReportConfig> {
    return this.http.get<ReportConfig>(null, apiDtnn.reportConfig.detail, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_CONFIG_REQUEST_ID.DETAIL),
      id,
    });
  }

  /**
   * Chỉ lấy nội dung .jrxml, không kèm metadata.
   *
   * Backend bọc trong `{ designTemplate }` chứ không trả chuỗi trần — xem
   * {@link DesignTemplatePayload} để biết vì sao.
   */
  getTemplate(id: number): Observable<DesignTemplatePayload> {
    return this.http.get<DesignTemplatePayload>(null, apiDtnn.reportConfig.template, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_CONFIG_REQUEST_ID.TEMPLATE),
      id,
    });
  }

  create(data: ReportConfigRequest): Observable<ReportConfig> {
    return this.http.post<ReportConfig, ReportConfigRequest>(null, data, apiDtnn.reportConfig.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_CONFIG_REQUEST_ID.CREATE),
    });
  }

  update(data: ReportConfigRequest): Observable<ReportConfig> {
    return this.http.put<ReportConfig, ReportConfigRequest>(null, data, apiDtnn.reportConfig.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_CONFIG_REQUEST_ID.UPDATE),
    });
  }

  /**
   * Backend trả `data: null` (chỉ có message). Bộ bóc envelope của `AppHttpApiService`
   * gặp `data` falsy sẽ trả về NGUYÊN object response — nên **đừng đọc giá trị phát ra**,
   * chỉ dùng tín hiệu hoàn tất.
   */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.reportConfig.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_CONFIG_REQUEST_ID.DELETE),
      id,
    });
  }

  getOptions(): Observable<ReportOption[]> {
    return this.http.get<ReportOption[]>(null, apiDtnn.reportConfig.options, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_CONFIG_REQUEST_ID.OPTIONS),
    });
  }

  getHistory(id: number): Observable<ReportConfigHistory[]> {
    return this.http.get<ReportConfigHistory[]>(null, apiDtnn.reportConfig.history, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_CONFIG_REQUEST_ID.HISTORY),
      id,
    });
  }
}
