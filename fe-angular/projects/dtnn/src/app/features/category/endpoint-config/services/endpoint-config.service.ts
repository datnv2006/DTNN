import { HttpContext, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { AppHttpApiService } from '@core/http-api.service';
import { TranslateService } from '@ngx-translate/core';
import type { Observable } from 'rxjs';
import { apiDtnn } from '../../../../core/api.dtnn.const';
import { ENDPOINT_CONFIG_REQUEST_ID } from '../constants/endpoint-config.const';
import type {
  EndpointConfig,
  EndpointConfigPageResponse,
  EndpointConfigRequest,
  EndpointConfigSearchParams,
  EndpointSummary,
  EndpointUsage,
} from '../dto/endpoint-config.dto';

@Injectable({ providedIn: 'root' })
export class EndpointConfigService {
  private readonly http = inject(AppHttpApiService);
  private readonly translate = inject(TranslateService);

  /**
   * Gắn `Accept-Language` theo ngôn ngữ GIAO DIỆN — cùng cách `goods.service.ts`.
   *
   * Backend chọn file thông báo (`messages_vi` / `messages`) theo header này. `app-interceptor.ts`
   * (file VENDORED, cấm sửa) chỉ gắn header ở nhánh làm mới token, nên request thường đi với ngôn ngữ
   * của TRÌNH DUYỆT: trình duyệt để tiếng Anh là toast lỗi ra tiếng Anh dù giao diện tiếng Việt.
   */
  private options(requestId: string): { context: HttpContext; headers: HttpHeaders } {
    return {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, requestId),
      headers: new HttpHeaders({ 'Accept-Language': this.translate.currentLang || 'vi' }),
    };
  }

  search(params: EndpointConfigSearchParams): Observable<EndpointConfigPageResponse> {
    const body = {
      filter: {
        ...(params.code ? { code: params.code } : {}),
        ...(params.name ? { name: params.name } : {}),
        ...(params.endpointType ? { endpointType: params.endpointType } : {}),
        ...(params.keyword ? { keyword: params.keyword } : {}),
        ...(params.active !== null && params.active !== undefined ? { active: params.active } : {}),
      },
      pagination: {
        page: params.page,
        size: params.pageSize,
      },
      sorts: [
        {
          field: params.sortField || 'code',
          direction: (params.sortDirection || 'ASC').toUpperCase(),
        },
      ],
    };

    return this.http.post<EndpointConfigPageResponse, typeof body>(
      null,
      body,
      apiDtnn.endpointConfig.search,
      this.options(ENDPOINT_CONFIG_REQUEST_ID.SEARCH),
    );
  }

  create(data: EndpointConfigRequest): Observable<EndpointConfig> {
    return this.http.post<EndpointConfig, EndpointConfigRequest>(
      null,
      data,
      apiDtnn.endpointConfig.create,
      this.options(ENDPOINT_CONFIG_REQUEST_ID.CREATE),
    );
  }

  update(data: EndpointConfigRequest): Observable<EndpointConfig> {
    return this.http.put<EndpointConfig, EndpointConfigRequest>(
      null,
      data,
      apiDtnn.endpointConfig.update,
      this.options(ENDPOINT_CONFIG_REQUEST_ID.UPDATE),
    );
  }

  /** Những chỗ đang trỏ vào điểm này — khóa trường, trường/lưới của chứng từ, lấy dữ liệu. */
  usedBy(id: number): Observable<EndpointUsage[]> {
    return this.http.get<EndpointUsage[]>(null, apiDtnn.endpointConfig.usedBy, {
      ...this.options(ENDPOINT_CONFIG_REQUEST_ID.USED_BY),
      id,
    });
  }

  summary(): Observable<EndpointSummary> {
    return this.http.get<EndpointSummary>(
      null,
      apiDtnn.endpointConfig.summary,
      this.options(ENDPOINT_CONFIG_REQUEST_ID.SUMMARY),
    );
  }

  /** Xóa ở đây là NGỪNG HOẠT ĐỘNG: chỗ khác trỏ vào điểm này bằng mã, không xóa cứng được. */
  deactivate(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.endpointConfig.delete, {
      ...this.options(ENDPOINT_CONFIG_REQUEST_ID.DELETE),
      id,
    });
  }

  /** Nguồn dropdown "Điểm kết nối" — lọc theo loại nếu truyền (vd `EXTERNAL_LOOKUP`). */
  active(endpointType?: string): Observable<EndpointConfig[]> {
    const url = endpointType
      ? `${apiDtnn.endpointConfig.active}?endpointType=${encodeURIComponent(endpointType)}`
      : apiDtnn.endpointConfig.active;
    return this.http.get<EndpointConfig[]>(null, url, this.options(ENDPOINT_CONFIG_REQUEST_ID.ACTIVE));
  }
}
