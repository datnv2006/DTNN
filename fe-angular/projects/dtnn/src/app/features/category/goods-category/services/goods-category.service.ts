import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable } from 'rxjs';
import { apiDtnn } from '../../../../core/api.dtnn.const';
import { GOODS_CATEGORY_PURPOSE_OTHER_CODE, GOODS_CATEGORY_REQUEST_ID } from '../constants/goods-category.const';
import {
  GoodsCategoryDto,
  GoodsCategoryImportResultDto,
  GoodsCategoryPageResponse,
  GoodsCategorySaveRequest,
  GoodsCategorySearchParams,
} from '../dto/goods-category.dto';

/**
 * Chuẩn hoá text trước khi gửi API (Rule §11.4): trim 2 đầu + gộp khoảng trắng giữa.
 * Trả `undefined` cho chuỗi rỗng để không gửi điều kiện lọc trống lên backend.
 */
const normalizeText = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : undefined;
};

@Injectable({ providedIn: 'root' })
export class GoodsCategoryService {
  private readonly http = inject(AppHttpApiService);
  private readonly rawHttp = inject(HttpClient);

  search(params: GoodsCategorySearchParams): Observable<GoodsCategoryPageResponse> {
    const body = {
      filter: {
        keyword: normalizeText(params.keyword),
        categoryCode: normalizeText(params.categoryCode),
        categoryName: normalizeText(params.categoryName || params.goodsClassName),
        goodsClassName: normalizeText(params.categoryName || params.goodsClassName),
        ministryCode: normalizeText(params.ministryCode),
        purpose: normalizeText(params.purpose),
        status: params.status,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [{ field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() }],
    };
    return this.http.post<GoodsCategoryPageResponse, typeof body>(null, body, apiDtnn.goodsCategory.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_CATEGORY_REQUEST_ID.SEARCH),
    });
  }

  create(data: GoodsCategorySaveRequest): Observable<GoodsCategoryDto> {
    return this.http.post<GoodsCategoryDto, GoodsCategorySaveRequest>(
      null,
      this.toPayload(data),
      apiDtnn.goodsCategory.create,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_CATEGORY_REQUEST_ID.CREATE),
      },
    );
  }

  update(data: GoodsCategorySaveRequest): Observable<GoodsCategoryDto> {
    return this.http.put<GoodsCategoryDto, GoodsCategorySaveRequest>(null, this.toPayload(data), apiDtnn.goodsCategory.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_CATEGORY_REQUEST_ID.UPDATE),
    });
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.goodsCategory.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_CATEGORY_REQUEST_ID.DELETE),
      id,
    });
  }

  /** Chuẩn hoá ở TẦNG SERVICE — biên vào/ra (Rule §11.2 · §11.4), không rải trong component. */
  private toPayload(data: GoodsCategorySaveRequest): GoodsCategorySaveRequest {
    const name = normalizeText(data.categoryName || data.goodsClassName) ?? '';
    const isOther = data.purpose === GOODS_CATEGORY_PURPOSE_OTHER_CODE;
    return {
      ...data,
      // Mã nhập tay khi tạo (md 21/10) — là khoá nên chỉ trim, không gộp khoảng trắng giữa;
      // khi sửa backend giữ mã cũ dù gửi gì.
      categoryCode: data.categoryCode?.trim() || undefined,
      categoryName: name,
      goodsClassName: name,
      ministryCode: data.ministryCode,
      purpose: data.purpose || null,
      purposeOther: isOther ? normalizeText(data.purposeOther) : null,
      description: normalizeText(data.description),
    };
  }

  uploadFile(
    file: File,
  ): Observable<{ key: string; name?: string; originalFilename?: string; size?: number; contentType?: string }> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<
      { key: string; name?: string; originalFilename?: string; size?: number; contentType?: string },
      FormData
    >(null, formData, apiDtnn.goodsCategory.uploadFile);
  }

  importExcel(file: File): Observable<GoodsCategoryImportResultDto | GoodsCategoryDto[]> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<GoodsCategoryImportResultDto | GoodsCategoryDto[], FormData>(
      null,
      formData,
      apiDtnn.goodsCategory.import,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_CATEGORY_REQUEST_ID.IMPORT),
      },
    );
  }

  exportExcel(params: Partial<GoodsCategorySearchParams>): Observable<Blob> {
    const body = {
      filter: {
        keyword: params.keyword,
        categoryCode: params.categoryCode,
        categoryName: params.categoryName || params.goodsClassName,
        goodsClassName: params.categoryName || params.goodsClassName,
        ministryCode: params.ministryCode,
        purpose: params.purpose,
        status: params.status,
      },
      pagination: { page: 1, size: 10000 },
      sorts: [{ field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() }],
    };
    return this.rawHttp.post(apiDtnn.goodsCategory.export, body, {
      responseType: 'blob',
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_CATEGORY_REQUEST_ID.EXPORT),
    });
  }

  downloadTemplate(): Observable<Blob> {
    return this.rawHttp.get(apiDtnn.goodsCategory.template, {
      responseType: 'blob',
      context: new HttpContext().set(HttpApiService.REQUEST_ID, GOODS_CATEGORY_REQUEST_ID.TEMPLATE),
    });
  }

  getActiveGoodsClassNames(): Observable<string[]> {
    return this.http.get<string[]>(null, apiDtnn.goodsCategory.activeClasses);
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
    return this.rawHttp.get(`${apiDtnn.goodsCategory.downloadFile}${query}`, {
      responseType: 'blob',
    });
  }
}
