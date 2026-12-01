import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { AppHttpApiService } from '@core/http-api.service';
import { apiDtnn } from '@core/api.dtnn.const';
import { Observable } from 'rxjs';
import { ReportOption } from '../../shared/dto/report-shared.dto';
import { CONNECTION_DEFAULT_SORT, CONNECTION_REQUEST_ID } from '../constants/connection.const';
import {
  ConnectionPageResponse,
  ConnectionRequest,
  ConnectionSearchParams,
  ReportConnection,
} from '../dto/connection.dto';

/** Cắt khoảng trắng 2 đầu trước khi gửi API (Rule §11.4). */
const trim = (value?: string | null): string | undefined => {
  const trimmed = value?.trim();
  return trimmed || undefined;
};

/**
 * CHỈ gọi HTTP. Không giữ state, không toast, không `subscribe` (Rule §3).
 *
 * `providedIn: 'root'` vì màn *Quản lý báo cáo* cũng cần `getOptions()` để đổ dropdown kết nối.
 */
@Injectable({ providedIn: 'root' })
export class ConnectionService {
  private readonly http = inject(AppHttpApiService);

  search(params: ConnectionSearchParams): Observable<ConnectionPageResponse> {
    const body = {
      filter: {
        code: trim(params.code),
        name: trim(params.name),
        url: trim(params.url),
        username: trim(params.username),
        driver: trim(params.driver),
        status: params.status ?? undefined,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || CONNECTION_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || CONNECTION_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
      ],
    };
    return this.http.post<ConnectionPageResponse, typeof body>(null, body, apiDtnn.reportConnection.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, CONNECTION_REQUEST_ID.SEARCH),
    });
  }

  getDetail(id: number): Observable<ReportConnection> {
    return this.http.get<ReportConnection>(null, apiDtnn.reportConnection.detail, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, CONNECTION_REQUEST_ID.DETAIL),
      id,
    });
  }

  create(data: ConnectionRequest): Observable<ReportConnection> {
    return this.http.post<ReportConnection, ConnectionRequest>(null, data, apiDtnn.reportConnection.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, CONNECTION_REQUEST_ID.CREATE),
    });
  }

  update(data: ConnectionRequest): Observable<ReportConnection> {
    return this.http.put<ReportConnection, ConnectionRequest>(null, data, apiDtnn.reportConnection.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, CONNECTION_REQUEST_ID.UPDATE),
    });
  }

  /**
   * Backend trả `data: null` (chỉ có message). Bộ bóc envelope của `AppHttpApiService`
   * gặp `data` falsy sẽ trả về NGUYÊN object response — nên **đừng đọc giá trị phát ra**,
   * chỉ dùng tín hiệu hoàn tất.
   */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.reportConnection.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, CONNECTION_REQUEST_ID.DELETE),
      id,
    });
  }

  getOptions(): Observable<ReportOption[]> {
    return this.http.get<ReportOption[]>(null, apiDtnn.reportConnection.options, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, CONNECTION_REQUEST_ID.OPTIONS),
    });
  }

  /**
   * Backend trả `data: null` (chỉ có message). Bộ bóc envelope của `AppHttpApiService`
   * gặp `data` falsy sẽ trả về NGUYÊN object response — nên **đừng đọc giá trị phát ra**,
   * chỉ dùng tín hiệu hoàn tất. Thất bại thì backend trả 400 kèm nguyên nhân.
   */
  testConnect(data: ConnectionRequest): Observable<void> {
    return this.http.post<void, ConnectionRequest>(null, data, apiDtnn.reportConnection.testConnect, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, CONNECTION_REQUEST_ID.TEST_CONNECT),
    });
  }
}
