import { HttpBackend, HttpClient, HttpContext, HttpResponse } from "@angular/common/http";
import { Injectable, inject } from "@angular/core";
import { AppHttpApiService } from "@core/http-api.service";
import { GoodsDto, Strategic, StrategicPageResponse, StrategicRequest, StrategicSearchParams } from "../dto/strategic.dto";
import { Observable } from "rxjs/internal/Observable";
import { apiDtnn } from "../../../../core/api.dtnn.const";
import { HttpApiService } from "@cdtnn-core/common";
import { TokenService } from "@core/services/token.service";
import { STRATEGIC_REQUEST_ID } from "../constants/strategic.const";
import { ApDomain } from "@features/category/ap-domain/dto/ap-domain.dto";
import { GoodsCategoryDto } from "@features/category/goods-category/dto/goods-category.dto";
import { Warehouse } from "@features/category/warehouse/dto/warehouse.dto";

const normalizeKey = (value?: string | null): string => (value ?? '').trim().replace(/\s+/g, ' ');

const normalizeText = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : undefined;
};

@Injectable({
  providedIn: 'root',
})
export class StrategicService {
  private readonly http = inject(AppHttpApiService);
  private readonly httpBackend = inject(HttpBackend);
  private readonly tokenService = inject(TokenService);
  private readonly rawHttp = new HttpClient(this.httpBackend);

  search(params: StrategicSearchParams): Observable<StrategicPageResponse> {
    const body = {
      filter: {
        // Tìm nhanh — backend quét GỘP 3 cột code/name/value.
        keyword: normalizeText(params.keyword),
        code: normalizeText(params.code),
        name: normalizeText(params.name),
        status: params.status,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        { field: params.sortField || 'strategicId', direction: (params.sortDirection || 'DESC').toUpperCase() },
 
      ],
    };
    return this.http.post<StrategicPageResponse, typeof body>(null, body, apiDtnn.strategic.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, STRATEGIC_REQUEST_ID.SEARCH),
    });
  }

  create(data: StrategicRequest): Observable<Strategic> {
    return this.http.post<Strategic, StrategicRequest>(null, this.toPayload(data), apiDtnn.strategic.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, STRATEGIC_REQUEST_ID.CREATE),
    });
  }

  update(data: StrategicRequest): Observable<Strategic> {
    return this.http.put<Strategic, StrategicRequest>(null, this.toPayload(data), apiDtnn.strategic.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, STRATEGIC_REQUEST_ID.UPDATE),
    });
  }

  /**
   * Xoá **mềm** không xoá dòng, nó set
   * `STATUS = 0` + ghi `UPDATED_BY`/`UPDATED_AT`. Bản ghi vẫn hiện trong danh sách với badge
   * *Hết hiệu lực*.
   */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.strategic.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, STRATEGIC_REQUEST_ID.DELETE),
      id,
    });
  }

  getByTypeActive(type: string): Observable<ApDomain[]> {
    return this.http.get<ApDomain[]>(null, apiDtnn.apDomain.byTypeActive, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, STRATEGIC_REQUEST_ID.BY_TYPE_ACTIVE),
      type,
    });
  }
  
  getCategoryCodes(): Observable<GoodsCategoryDto[]> {
    return this.http.get<GoodsCategoryDto[]>(null, apiDtnn.strategic.categoryCodes, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, STRATEGIC_REQUEST_ID.BY_TYPE_ACTIVE),
    });
  }
  
   getGoodsCodes(categoryCode: number|null|undefined): Observable<GoodsDto[]> {
    return this.http.get<GoodsDto[]>(null, apiDtnn.strategic.goodsCategories, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, STRATEGIC_REQUEST_ID.BY_TYPE_ACTIVE),
      categoryCode,
    });
  }

  getResponsibleUnits(): Observable<Warehouse[]> {
    return this.http.get<Warehouse[]>(null, apiDtnn.strategic.warehouse, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, STRATEGIC_REQUEST_ID.BY_TYPE_ACTIVE),
    });
  }

    exportExcel(params: StrategicSearchParams): Observable<Blob> {
      const body = {
      filter: {
            code: params.code,
            name: params.name,
            status: params.status,
            keyword: params.keyword,
        },
        pagination: { page: params.page, size: params.pageSize },
        sorts: [
            { field: params.sortField || 'strategicId', direction: (params.sortDirection || 'DESC').toUpperCase() },
        ],
      };
  
      return this.http.post<Blob, typeof body>(null, body, apiDtnn.strategic.exportExcel, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, STRATEGIC_REQUEST_ID.EXPORT_EXCEL),
        responseType: 'blob' as 'json',
      });
    }

  importExcel(file: File): Observable<HttpResponse<Blob>> {
    const formData = new FormData();
    formData.append('file', file);
    const token = this.tokenService.getAccessToken();
    const headers: Record<string, string> = {};
    if (token) {
      headers['Authorization'] = `Bearer ${token}`;
    }

    return this.rawHttp.post(apiDtnn.strategic.importExcel, formData, {
      headers,
      responseType: 'blob',
      observe: 'response',
    });
  }

   /**
     * Tải file Excel mẫu (.xlsx) từ Backend.
     */
    downloadTemplate(): Observable<Blob> {
      return this.http.get<Blob>(null, apiDtnn.strategic.template, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, STRATEGIC_REQUEST_ID.TEMPLATE),
        responseType: 'blob' as 'json',
      });
    }

  /** Chuẩn hoá ở TẦNG SERVICE — biên vào/ra (Rule §11.2 · §11.4), không rải trong component. */
  private toPayload(data: StrategicRequest): StrategicRequest {
    return {
      ...data,
        code: normalizeKey(data.code),
        name: normalizeText(data.name) ?? '',
        startingFrom: normalizeText(data.startingFrom) ?? '',
        startingTo: normalizeText(data.startingTo) ?? '',
        content: normalizeText(data.content) ?? '',
    };
  }
}