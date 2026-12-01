import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable } from 'rxjs';
import { apiDtnn } from '../../../../core/api.dtnn.const';
import { INSPECTION_ORG_REQUEST_ID } from '../constants/inspection-org.const';
import {
  InspectionOrgDto,
  InspectionOrgImportResultDto,
  InspectionOrgPageResponse,
  InspectionOrgSearchParams,
} from '../dto/inspection-org.dto';

/**
 * Chuẩn hoá text trước khi gửi API (Rule §11.4): trim 2 đầu + gộp khoảng trắng giữa.
 * Trả `undefined` cho chuỗi rỗng để không gửi điều kiện lọc trống lên backend.
 */
const normalizeText = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : undefined;
};

/** Chuỗi bắt buộc của payload: trim + gộp khoảng trắng, rỗng thì `''` để backend báo "Vui lòng nhập". */
const normalizeRequired = (value?: string | null): string => normalizeText(value) ?? '';

/** Kết quả endpoint upload tệp: khóa lưu trữ là `fullKey` (hoặc `key`); có thể bọc trong `data`. */
export type UploadedFile = {
  fullKey?: string;
  key?: string;
  name?: string;
  originalFilename?: string;
  size?: number;
  contentType?: string;
};

@Injectable({ providedIn: 'root' })
export class InspectionOrgService {
  private readonly http = inject(AppHttpApiService);
  private readonly rawHttp = inject(HttpClient);

  /** Bộ lọc gửi lên backend — dùng chung cho Tìm kiếm và Xuất Excel để hai nơi không lệch nhau. */
  private toFilter(params: Partial<InspectionOrgSearchParams>) {
    return {
      keyword: normalizeText(params.keyword),
      shortName: normalizeText(params.shortName),
      orgType: normalizeText(params.orgType),
      representative: normalizeText(params.representative),
      representativeIdNo: normalizeText(params.representativeIdNo),
      province: normalizeText(params.province),
      ward: normalizeText(params.ward),
      registrationNo: normalizeText(params.registrationNo),
      phone: normalizeText(params.phone),
      email: normalizeText(params.email),
      registrationEffectiveFrom: params.registrationEffectiveFrom,
      registrationEffectiveTo: params.registrationEffectiveTo,
      registrationExpiryFrom: params.registrationExpiryFrom,
      registrationExpiryTo: params.registrationExpiryTo,
      foundedFrom: params.foundedFrom,
      foundedTo: params.foundedTo,
      updatedFrom: params.updatedFrom,
      updatedTo: params.updatedTo,
      updatedBy: normalizeText(params.updatedBy),
      status: params.status,
    };
  }

  private toSorts(params: Partial<InspectionOrgSearchParams>) {
    return [{ field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() }];
  }

  search(params: InspectionOrgSearchParams): Observable<InspectionOrgPageResponse> {
    const body = {
      filter: this.toFilter(params),
      pagination: { page: params.page, size: params.pageSize },
      sorts: this.toSorts(params),
    };
    return this.http.post<InspectionOrgPageResponse, typeof body>(null, body, apiDtnn.inspectionOrg.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, INSPECTION_ORG_REQUEST_ID.SEARCH),
    });
  }

  create(data: InspectionOrgDto): Observable<InspectionOrgDto> {
    return this.http.post<InspectionOrgDto, InspectionOrgDto>(null, this.toPayload(data), apiDtnn.inspectionOrg.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, INSPECTION_ORG_REQUEST_ID.CREATE),
    });
  }

  update(data: InspectionOrgDto): Observable<InspectionOrgDto> {
    return this.http.put<InspectionOrgDto, InspectionOrgDto>(null, this.toPayload(data), apiDtnn.inspectionOrg.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, INSPECTION_ORG_REQUEST_ID.UPDATE),
    });
  }

  /** Xóa mềm: backend chuyển Hết hiệu lực, bản ghi vẫn còn trong danh sách. */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.inspectionOrg.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, INSPECTION_ORG_REQUEST_ID.DELETE),
      id,
    });
  }

  /** Chuẩn hoá ở TẦNG SERVICE — biên vào/ra (Rule §11.2 · §11.4), không rải trong component. */
  private toPayload(data: InspectionOrgDto): InspectionOrgDto {
    return {
      ...data,
      taxCode: normalizeRequired(data.taxCode),
      name: normalizeRequired(data.name),
      shortName: normalizeText(data.shortName),
      orgTypeOther: normalizeText(data.orgTypeOther),
      representative: normalizeRequired(data.representative),
      representativeIdNo: normalizeRequired(data.representativeIdNo),
      address: normalizeRequired(data.address),
      phone: normalizeRequired(data.phone),
      email: normalizeText(data.email),
      website: normalizeText(data.website),
      registrationNo: normalizeRequired(data.registrationNo),
      note: normalizeText(data.note),
    };
  }

  /** Upload tệp đính kèm lên storage trước, gửi khóa kèm body create/update (cùng cách GoodsCategory). */
  uploadFile(file: File): Observable<UploadedFile> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<UploadedFile, FormData>(null, formData, apiDtnn.inspectionOrg.uploadFile);
  }

  importExcel(file: File): Observable<InspectionOrgImportResultDto> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<InspectionOrgImportResultDto, FormData>(null, formData, apiDtnn.inspectionOrg.import, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, INSPECTION_ORG_REQUEST_ID.IMPORT),
    });
  }

  /** Xuất TOÀN BỘ bản ghi khớp bộ lọc — backend bỏ qua phân trang, nên không gửi `pagination`. */
  exportExcel(params: Partial<InspectionOrgSearchParams>): Observable<Blob> {
    const body = { filter: this.toFilter(params), sorts: this.toSorts(params) };
    return this.rawHttp.post(apiDtnn.inspectionOrg.export, body, {
      responseType: 'blob',
      context: new HttpContext().set(HttpApiService.REQUEST_ID, INSPECTION_ORG_REQUEST_ID.EXPORT),
    });
  }

  downloadTemplate(): Observable<Blob> {
    return this.rawHttp.get(apiDtnn.inspectionOrg.template, {
      responseType: 'blob',
      context: new HttpContext().set(HttpApiService.REQUEST_ID, INSPECTION_ORG_REQUEST_ID.TEMPLATE),
    });
  }

  downloadFile(fileId?: number, fileUrl?: string, filename?: string): Observable<Blob> {
    const params: string[] = [];
    if (fileId) {
      params.push(`fileId=${encodeURIComponent(fileId)}`);
    }
    if (fileUrl) {
      params.push(`path=${encodeURIComponent(fileUrl)}`);
    }
    if (filename) {
      params.push(`filename=${encodeURIComponent(filename)}`);
    }
    const query = params.length > 0 ? `?${params.join('&')}` : '';
    return this.rawHttp.get(`${apiDtnn.inspectionOrg.downloadFile}${query}`, { responseType: 'blob' });
  }
}
