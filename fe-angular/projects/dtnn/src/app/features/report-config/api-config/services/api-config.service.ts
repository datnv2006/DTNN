import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable } from 'rxjs';
import { ReportOption } from '../../shared/dto/report-shared.dto';
import { API_CONFIG_DEFAULT_SORT, API_CONFIG_REQUEST_ID } from '../constants/api-config.const';
import {
  ApiConfigPageResponse,
  ApiConfigRequest,
  ApiConfigSearchParams,
  ReportApi,
} from '../dto/api-config.dto';

const trim = (value?: string | null): string | undefined => {
  const trimmed = value?.trim();
  return trimmed || undefined;
};

/** `providedIn: 'root'` — màn cấu hình tham số báo cáo cũng cần `getOptions()`. */
@Injectable({ providedIn: 'root' })
export class ApiConfigService {
  private readonly http = inject(AppHttpApiService);

  search(params: ApiConfigSearchParams): Observable<ApiConfigPageResponse> {
    const body = {
      filter: {
        code: trim(params.code),
        name: trim(params.name),
        type: params.type ?? undefined,
        reportConnectionId: params.reportConnectionId ?? undefined,
        status: params.status ?? undefined,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || API_CONFIG_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || API_CONFIG_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
      ],
    };
    return this.http.post<ApiConfigPageResponse, typeof body>(null, body, apiDtnn.reportApi.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, API_CONFIG_REQUEST_ID.SEARCH),
    });
  }

  getDetail(id: number): Observable<ReportApi> {
    return this.http.get<ReportApi>(null, apiDtnn.reportApi.detail, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, API_CONFIG_REQUEST_ID.DETAIL),
      id,
    });
  }

  create(data: ApiConfigRequest): Observable<ReportApi> {
    return this.http.post<ReportApi, ApiConfigRequest>(null, data, apiDtnn.reportApi.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, API_CONFIG_REQUEST_ID.CREATE),
    });
  }

  update(data: ApiConfigRequest): Observable<ReportApi> {
    return this.http.put<ReportApi, ApiConfigRequest>(null, data, apiDtnn.reportApi.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, API_CONFIG_REQUEST_ID.UPDATE),
    });
  }

  /**
   * Backend trả `data: null` (chỉ có message). Bộ bóc envelope của `AppHttpApiService`
   * gặp `data` falsy sẽ trả về NGUYÊN object response — nên **đừng đọc giá trị phát ra**,
   * chỉ dùng tín hiệu hoàn tất.
   */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.reportApi.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, API_CONFIG_REQUEST_ID.DELETE),
      id,
    });
  }

  getOptions(): Observable<ReportOption[]> {
    return this.http.get<ReportOption[]>(null, apiDtnn.reportApi.options, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, API_CONFIG_REQUEST_ID.OPTIONS),
    });
  }
}
