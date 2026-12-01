import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { map, type Observable } from 'rxjs';
import { DOC_FIELD_KEY_REQUEST_ID } from '../constants/doc-field-key.const';
import type {
  DocFieldKeyDto,
  DocFieldKeyPageResponse,
  DocFieldKeySearchParams,
  DocFieldKeySummary,
  DocFieldKeyUsage,
} from '../dto/doc-field-key.dto';

@Injectable({ providedIn: 'root' })
export class DocFieldKeyService {
  private readonly http = inject(AppHttpApiService);

  search(params: DocFieldKeySearchParams): Observable<DocFieldKeyPageResponse> {
    const body = {
      filter: {
        ...(params.keyword ? { keyword: params.keyword } : {}),
        ...(params.dataType ? { dataType: params.dataType } : {}),
        ...(params.status !== null && params.status !== undefined ? { status: params.status } : {}),
      },
      pagination: {
        page: params.page,
        size: params.pageSize,
      },
      sorts: [
        {
          field: params.sortField || 'fieldKey',
          direction: (params.sortDirection || 'ASC').toUpperCase(),
        },
      ],
    };

    return this.http.post<DocFieldKeyPageResponse, typeof body>(null, body, apiDtnn.docFieldKey.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_FIELD_KEY_REQUEST_ID.search),
    });
  }

  getById(id: number): Observable<DocFieldKeyDto> {
    return this.http.get<DocFieldKeyDto>(null, apiDtnn.docFieldKey.byId, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_FIELD_KEY_REQUEST_ID.byId),
      id,
    });
  }

  /**
   * Toàn bộ khoá trường còn hiệu lực — nguồn cho các ô chọn "Thêm trường/cột" ở màn Danh mục
   * chứng từ. `pageSize` lớn vì đây là danh mục nền (vài trăm dòng), không cần phân trang thật.
   */
  listActive(): Observable<DocFieldKeyDto[]> {
    return this.search({ page: 1, pageSize: 1000, status: 1, sortField: 'fieldKey', sortDirection: 'ASC' }).pipe(
      map((res) => res.content || []),
    );
  }

  getSummary(): Observable<DocFieldKeySummary> {
    return this.http.get<DocFieldKeySummary>(null, apiDtnn.docFieldKey.summary, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_FIELD_KEY_REQUEST_ID.summary),
    });
  }

  getUsedBy(id: number): Observable<DocFieldKeyUsage[]> {
    return this.http.get<DocFieldKeyUsage[]>(null, apiDtnn.docFieldKey.usedBy, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_FIELD_KEY_REQUEST_ID.usedBy),
      id,
    });
  }

  create(data: Partial<DocFieldKeyDto>): Observable<DocFieldKeyDto> {
    return this.http.post<DocFieldKeyDto, Partial<DocFieldKeyDto>>(null, data, apiDtnn.docFieldKey.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_FIELD_KEY_REQUEST_ID.create),
    });
  }

  update(data: Partial<DocFieldKeyDto>): Observable<DocFieldKeyDto> {
    return this.http.put<DocFieldKeyDto, Partial<DocFieldKeyDto>>(null, data, apiDtnn.docFieldKey.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_FIELD_KEY_REQUEST_ID.update),
    });
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.docFieldKey.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, DOC_FIELD_KEY_REQUEST_ID.delete),
      id,
    });
  }
}
