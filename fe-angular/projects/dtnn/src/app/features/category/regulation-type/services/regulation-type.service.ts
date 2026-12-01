import { HttpBackend, HttpClient, HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { TokenService } from '@core/services/token.service';
import { map, Observable } from 'rxjs';
import { REGULATION_TYPE_REQUEST_ID, REGULATION_TYPE_TIE_BREAK_SORT } from '../constants/regulation-type.const';
import {
  RegulationType,
  RegulationTypePageResponse,
  RegulationTypeRequest,
  RegulationTypeSearchParams,
} from '../dto/regulation-type.dto';
import { ApDomain } from '../../ap-domain/dto/ap-domain.dto';

const normalizeText = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : undefined;
};

const normalizeMultiline = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim();
  return cleaned.length ? cleaned : undefined;
};

const normalizeKey = (value?: string | null): string => (value ?? '').trim().replace(/\s+/g, ' ');

@Injectable({
  providedIn: 'root',
})
export class RegulationTypeService {
  private readonly http = inject(AppHttpApiService);
  private readonly httpBackend = inject(HttpBackend);
  private readonly tokenService = inject(TokenService);
  private readonly rawHttp = new HttpClient(this.httpBackend);

  private getAuthHeaders(): Record<string, string> {
    const token = this.tokenService.getAccessToken();
    return token ? { Authorization: `Bearer ${token}` } : {};
  }

  search(params: RegulationTypeSearchParams): Observable<RegulationTypePageResponse> {
    const body = {
      filter: {
        keyword: normalizeText(params.keyword),
        standardType: normalizeText(params.standardType),
        issuerCode: normalizeText(params.issuerCode),
        status: params.status,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        { field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() },
        { field: REGULATION_TYPE_TIE_BREAK_SORT.field, direction: REGULATION_TYPE_TIE_BREAK_SORT.direction },
      ],
    };
    return this.http.post<RegulationTypePageResponse, typeof body>(null, body, apiDtnn.regulationType.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REGULATION_TYPE_REQUEST_ID.SEARCH),
    });
  }

  create(data: RegulationTypeRequest, files?: File[]): Observable<RegulationType> {
    const formData = new FormData();

    formData.append('data', new Blob([JSON.stringify(this.toPayload(data))], { type: 'application/json' }));

    if (files && files.length > 0) {
      files.forEach((file) => {
        formData.append('files', file);
      });
    }

    return this.rawHttp
      .post<any>(apiDtnn.regulationType.create, formData, {
        headers: this.getAuthHeaders(),
      })
      .pipe(map((res) => (res?.data !== undefined ? res.data : res)));
  }

  update(data: RegulationTypeRequest, files?: File[]): Observable<RegulationType> {
    const formData = new FormData();

    formData.append('data', new Blob([JSON.stringify(this.toPayload(data))], { type: 'application/json' }));

    if (files && files.length > 0) {
      files.forEach((file) => {
        formData.append('files', file);
      });
    }

    return this.rawHttp
      .put<any>(apiDtnn.regulationType.update, formData, {
        headers: this.getAuthHeaders(),
      })
      .pipe(map((res) => (res?.data !== undefined ? res.data : res)));
  }

  /** Xóa mềm 'status = 0' - Hết hiệu lực */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.regulationType.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REGULATION_TYPE_REQUEST_ID.DELETE),
      id,
    });
  }

  getByTypeActive(type: string): Observable<ApDomain[]> {
    return this.http.get<ApDomain[]>(null, apiDtnn.apDomain.byTypeActive, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REGULATION_TYPE_REQUEST_ID.BY_TYPE_ACTIVE),
      type,
    });
  }

  getByTypeAndStatus(type: string, status: number): Observable<ApDomain[]> {
    return this.http.get<ApDomain[]>(null, apiDtnn.apDomain.byType, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REGULATION_TYPE_REQUEST_ID.BY_TYPE_ACTIVE),
      type,
      status,
    });
  }

  getByGoodsCategoryId(goodsCategoryId: number): Observable<RegulationType[]> {
    return this.http.get<RegulationType[]>(null, apiDtnn.regulationType.byGoodsCategory, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REGULATION_TYPE_REQUEST_ID.BY_GOODS_CATEGORY),
      goodsCategoryId,
    });
  }

  /** Lấy danh sách DISTINCT GOODS_CLASS_NAME để làm dropdown "Loại hàng áp dụng" */
  getActiveGoodsClassNames(): Observable<string[]> {
    return this.http.get<string[]>(null, apiDtnn.goodsCategory.activeClasses, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REGULATION_TYPE_REQUEST_ID.BY_TYPE_ACTIVE),
    });
  }

  /** Lấy danh sách StandardType từ enum để làm dropdown "Loại tài liệu" */
  getStandardTypes(): Observable<Array<{ code: string; name: string }>> {
    return this.http.get<Array<{ code: string; name: string }>>(null, apiDtnn.regulationType.standardTypes, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REGULATION_TYPE_REQUEST_ID.BY_TYPE_ACTIVE),
    });
  }

  /**
   * Import danh sách loại văn bản từ file Excel/CSV
   *
   * @param file - File Excel/CSV
   * @return Observable<{success, failed, fileContent?, fileName?, errors?}> - Kết quả import
   */
  importFromExcel(
    file: File,
  ): Observable<{
    success: number;
    failed: number;
    fileContent?: string;
    fileName?: string;
    errors?: Array<{ row: number; message: string }>;
  }> {
    const formData = new FormData();
    formData.append('file', file);

    return this.http.post<
      {
        success: number;
        failed: number;
        fileContent?: string;
        fileName?: string;
        errors?: Array<{ row: number; message: string }>;
      },
      FormData
    >(null, formData, apiDtnn.regulationType.import, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REGULATION_TYPE_REQUEST_ID.IMPORT),
    });
  }

  /**
   * Tải file template Excel để import
   *
   * @return Observable<Blob> - File Excel template
   */
  downloadImportTemplate(): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.regulationType.importTemplate, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REGULATION_TYPE_REQUEST_ID.EXPORT_TEMPLATE),
      responseType: 'blob' as 'json',
    });
  }

  /**
   * Xuất danh sách loại văn bản ra file Excel
   *
   * @param params - Tham số filter (giống search)
   * @return Observable<Blob> - File Excel
   */
  exportToExcel(params: RegulationTypeSearchParams): Observable<Blob> {
    const body = {
      filter: {
        keyword: normalizeText(params.keyword),
        standardType: normalizeText(params.standardType),
        issuerCode: normalizeText(params.issuerCode),
        status: params.status,
      },
    };

    return this.http.post<Blob, typeof body>(null, body, apiDtnn.regulationType.export, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REGULATION_TYPE_REQUEST_ID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }

  /**
   * Tải file đính kèm theo Document ID
   *
   * @param documentId - ID của document
   * @return Observable<Blob> - File nhị phân
   */
  downloadAttachment(documentId: number): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.regulationType.downloadAttachment, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, REGULATION_TYPE_REQUEST_ID.EXPORT),
      documentId,
      responseType: 'blob' as 'json',
    });
  }

  private toPayload(data: RegulationTypeRequest): RegulationTypeRequest {
    return {
      ...data,
      docCode: normalizeKey(data.docCode),
      standardType: normalizeKey(data.standardType),
      standardTypeOther: normalizeText(data.standardTypeOther),
      symbol: normalizeKey(data.symbol),
      docName: normalizeText(data.docName) ?? '',
      goodClassName: normalizeText(data.goodClassName) ?? '',
      issuerCode: normalizeKey(data.issuerCode),
      issuedDate: data.issuedDate ? normalizeKey(data.issuedDate) : null,
      effectiveDate: data.effectiveDate ? normalizeKey(data.effectiveDate) : null,
      circularNo: normalizeText(data.circularNo),
      circularEffectiveDate: data.circularEffectiveDate ? normalizeKey(data.circularEffectiveDate) : null,
      circularIssuerCode: normalizeKey(data.circularIssuerCode),
      note: normalizeMultiline(data.note),
    };
  }
}
