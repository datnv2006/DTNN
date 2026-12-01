import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { toApiDate } from '@utils/format-date';
import { Observable } from 'rxjs';
import { GOODS_COMPONENT_REQUEST_ID, GoodsComponentType } from '../constants/goods-component.const';
import {
  GoodsComponent,
  GoodsComponentImportResult,
  GoodsComponentPageResponse,
  GoodsComponentRequest,
  GoodsComponentSearchParams,
  GoodsComponentTreeNode,
} from '../dto/goods-component.dto';

const normalizeText = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : undefined;
};

@Injectable({ providedIn: 'root' })
export class GoodsComponentService {
  private readonly http = inject(AppHttpApiService);

  private context(requestId: string): { context: HttpContext } {
    return { context: new HttpContext().set(HttpApiService.REQUEST_ID, requestId) };
  }

  /** Cây hàng hóa vật tư kèm số đếm của tab `type`. */
  getTree(type: GoodsComponentType): Observable<GoodsComponentTreeNode[]> {
    return this.http.get<GoodsComponentTreeNode[]>(null, apiDtnn.goodsComponent.tree, {
      ...this.context(GOODS_COMPONENT_REQUEST_ID.TREE),
      type,
    });
  }

  search(params: GoodsComponentSearchParams): Observable<GoodsComponentPageResponse> {
    const body = {
      filter: {
        componentType: params.componentType,
        // Chỉ gửi 1 trong 2: nút hàng hóa (kèm nút con) hoặc cả loại hàng.
        goodsId: params.goodsId ?? undefined,
        goodsCategoryId: params.goodsCategoryId ?? undefined,
        keyword: normalizeText(params.keyword),
        status: params.status ?? undefined,
        updatedFrom: toApiDate(params.updatedFrom) ?? undefined,
        updatedTo: toApiDate(params.updatedTo) ?? undefined,
      },
      pagination: { page: params.page, size: params.pageSize },
    };
    return this.http.post<GoodsComponentPageResponse, typeof body>(
      null,
      body,
      apiDtnn.goodsComponent.search,
      this.context(GOODS_COMPONENT_REQUEST_ID.SEARCH),
    );
  }

  create(data: GoodsComponentRequest): Observable<GoodsComponent> {
    return this.http.post<GoodsComponent, GoodsComponentRequest>(
      null,
      data,
      apiDtnn.goodsComponent.create,
      this.context(GOODS_COMPONENT_REQUEST_ID.CREATE),
    );
  }

  update(data: GoodsComponentRequest): Observable<GoodsComponent> {
    return this.http.put<GoodsComponent, GoodsComponentRequest>(
      null,
      data,
      apiDtnn.goodsComponent.update,
      this.context(GOODS_COMPONENT_REQUEST_ID.UPDATE),
    );
  }

  /** Xóa mềm: chuyển Hết hiệu lực. */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.goodsComponent.delete, {
      ...this.context(GOODS_COMPONENT_REQUEST_ID.DELETE),
      id,
    });
  }

  downloadImportTemplate(type: GoodsComponentType): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.goodsComponent.importTemplate, {
      ...this.context(GOODS_COMPONENT_REQUEST_ID.IMPORT_TEMPLATE),
      type,
      responseType: 'blob' as 'json',
    });
  }

  importExcel(type: GoodsComponentType, file: File): Observable<GoodsComponentImportResult> {
    const formData = new FormData();
    formData.append('file', file);

    return this.http.post<GoodsComponentImportResult, FormData>(null, formData, apiDtnn.goodsComponent.import, {
      ...this.context(GOODS_COMPONENT_REQUEST_ID.IMPORT),
      type,
    });
  }
}
