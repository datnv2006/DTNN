import { HttpContext, HttpResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable } from 'rxjs';
import {
  EXPORT_HISTORY_DEFAULT_SORT,
  EXPORT_HISTORY_REQUEST_ID,
} from '../constants/export-history.const';
import { ExportHistoryPageResponse, ExportHistorySearchParams } from '../dto/export-history.dto';

const trim = (value?: string | null): string | undefined => {
  const trimmed = value?.trim();
  return trimmed || undefined;
};

@Injectable()
export class ExportHistoryService {
  private readonly http = inject(AppHttpApiService);

  search(params: ExportHistorySearchParams): Observable<ExportHistoryPageResponse> {
    const body = {
      filter: {
        reportCode: trim(params.reportCode),
        reportName: trim(params.reportName),
        note: trim(params.note),
        status: params.status ?? undefined,
        reportConfigId: params.reportConfigId ?? undefined,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || EXPORT_HISTORY_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || EXPORT_HISTORY_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
      ],
    };
    return this.http.post<ExportHistoryPageResponse, typeof body>(null, body, apiDtnn.reportHistory.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, EXPORT_HISTORY_REQUEST_ID.SEARCH),
    });
  }

  /**
   * Tải file kết quả.
   *
   * Trả BINARY nên phải `responseType: 'blob'` + `observe: 'response'` (cần đọc header
   * `Content-Disposition` để lấy tên file) — xem `shared/services/file-download.util.ts`.
   */
  download(id: number): Observable<HttpResponse<Blob>> {
    return this.http.get<HttpResponse<Blob>>(null, apiDtnn.reportHistory.download, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, EXPORT_HISTORY_REQUEST_ID.DOWNLOAD),
      id,
      responseType: 'blob',
      observe: 'response',
    });
  }
}
