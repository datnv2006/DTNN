import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable } from 'rxjs';
import { ReportOption } from '../../shared/dto/report-shared.dto';
import { REPORT_GROUP_DEFAULT_SORT, REPORT_GROUP_REQUEST_ID } from '../constants/report-group.const';
import {
  ReportGroup,
  ReportGroupPageResponse,
  ReportGroupRequest,
  ReportGroupSearchParams,
} from '../dto/report-group.dto';

const trim = (value?: string | null): string | undefined => {
  const trimmed = value?.trim();
  return trimmed || undefined;
};

/** `providedIn: 'root'` — màn Quản lý báo cáo cũng dùng `getOptions()` để đổ dropdown nhóm. */
@Injectable({ providedIn: 'root' })
export class ReportGroupService {
  private readonly http = inject(AppHttpApiService);

  search(params: ReportGroupSearchParams): Observable<ReportGroupPageResponse> {
    const body = {
      filter: {
        code: trim(params.code),
        name: trim(params.name),
        status: params.status ?? undefined,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || REPORT_GROUP_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || REPORT_GROUP_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
      ],
    };
    return this.http.post<ReportGroupPageResponse, typeof body>(null, body, apiDtnn.reportGroup.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_GROUP_REQUEST_ID.SEARCH),
    });
  }

  getDetail(id: number): Observable<ReportGroup> {
    return this.http.get<ReportGroup>(null, apiDtnn.reportGroup.detail, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_GROUP_REQUEST_ID.DETAIL),
      id,
    });
  }

  create(data: ReportGroupRequest): Observable<ReportGroup> {
    return this.http.post<ReportGroup, ReportGroupRequest>(null, data, apiDtnn.reportGroup.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_GROUP_REQUEST_ID.CREATE),
    });
  }

  update(data: ReportGroupRequest): Observable<ReportGroup> {
    return this.http.put<ReportGroup, ReportGroupRequest>(null, data, apiDtnn.reportGroup.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_GROUP_REQUEST_ID.UPDATE),
    });
  }

  /**
   * Backend trả `data: null` (chỉ có message). Bộ bóc envelope của `AppHttpApiService`
   * gặp `data` falsy sẽ trả về NGUYÊN object response — nên **đừng đọc giá trị phát ra**,
   * chỉ dùng tín hiệu hoàn tất.
   */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.reportGroup.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_GROUP_REQUEST_ID.DELETE),
      id,
    });
  }

  /** Nhóm đang hiệu lực, kèm `parentId` để dựng cây / chọn nhóm cha. */
  getOptions(): Observable<ReportOption[]> {
    return this.http.get<ReportOption[]>(null, apiDtnn.reportGroup.options, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_GROUP_REQUEST_ID.OPTIONS),
    });
  }
}
