import { inject, Injectable } from '@angular/core';
import { HttpContext, HttpHeaders, HttpResponse } from '@angular/common/http';
import { map, Observable } from 'rxjs';
import { AppHttpApiService } from '@core/http-api.service';
import { HttpApiService } from '@cdtnn-core/common';
import { TranslateService } from '@ngx-translate/core';
import { apiDtnn } from '../../../../core/api.dtnn.const';
import { GOODS_REQUEST_ID } from '../constants/goods.const';
import {
  Goods,
  GoodsAttribute,
  GoodsAttributeValue,
  GoodsCategoryTreeNode,
  GoodsChildDto,
  GoodsSubmitPayload,
} from '../dto/goods.dto';

function getResponseArray(response: unknown): unknown[] {
  if (Array.isArray(response)) {
    return response;
  }
  if (response === null || typeof response !== 'object') {
    return [];
  }

  const record = response as Record<string, unknown>;
  if (Array.isArray(record['data'])) {
    return record['data'];
  }
  if (Array.isArray(record['content'])) {
    return record['content'];
  }
  return [];
}

function toDisplayString(...values: unknown[]): string {
  for (const value of values) {
    if (typeof value === 'string' || typeof value === 'number' || typeof value === 'boolean') {
      return String(value);
    }
  }
  return '';
}

@Injectable({ providedIn: 'root' })
export class GoodsService {
  private readonly http = inject(AppHttpApiService);
  private readonly translate = inject(TranslateService);

  private localeHeaders(): { headers: HttpHeaders } {
    return { headers: new HttpHeaders({ 'Accept-Language': this.translate.currentLang || 'vi' }) };
  }

  private context(requestId: string): { context: HttpContext; headers: HttpHeaders } {
    return {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, requestId),
    };
  }

  private toFormData(data: GoodsSubmitPayload): FormData {
    const formData = new FormData();
    const attachments = data.attachments ?? [];
    const { attachments: _attachments, ...goodsData } = data;
    const metadata = attachments.map(({ file, fileUrl, id, ...item }) => item);

    formData.append(
      'data',
      new Blob([JSON.stringify({ ...goodsData, attachments: metadata })], { type: 'application/json' }),
    );
    for (const attachment of attachments) {
      if (attachment.file) {
        formData.append('files', attachment.file);
      }
    }
    return formData;
  }

  create(data: GoodsSubmitPayload): Observable<Goods> {
    return this.http.post<Goods, FormData>(
      null,
      this.toFormData({ ...data, parentId: data.parentId ?? null }),
      apiDtnn.goods.create,
      this.context(GOODS_REQUEST_ID.CREATE),
    );
  }

  update(data: GoodsSubmitPayload): Observable<Goods> {
    return this.http.put<Goods, FormData>(null, this.toFormData(data), apiDtnn.goods.update, this.context(GOODS_REQUEST_ID.UPDATE));
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.goods.delete, {
      ...this.context(GOODS_REQUEST_ID.DELETE),
      id,
    });
  }

  getTree(): Observable<GoodsCategoryTreeNode[]> {
    return this.http.get<GoodsCategoryTreeNode[]>(null, apiDtnn.goods.getTree, this.context(GOODS_REQUEST_ID.GET_TREE));
  }

  getDetail(id: number): Observable<Goods> {
    return this.http.get<Goods>(null, apiDtnn.goods.getDetail, {
      ...this.context(GOODS_REQUEST_ID.GET_GOODS_DETAIL),
      id,
    });
  }

  getChildren(id: number): Observable<GoodsChildDto[]> {
    return this.http.get<GoodsChildDto[]>(null, apiDtnn.goods.getChildren, {
      ...this.context(GOODS_REQUEST_ID.GET_CHILDREN),
      id,
    });
  }

  getAttributesByGoods(id: number): Observable<GoodsAttribute[]> {
    return this.http.get<unknown>(null, apiDtnn.goods.attributes, { ...this.localeHeaders(), id }).pipe(
      map((response) => this.mapGoodsAttributes(response)),
    );
  }

  getAttributesByGoodsCategory(goodsCategoryId: number): Observable<GoodsAttribute[]> {
    return this.http.get<unknown>(null, apiDtnn.goods.attributesByGoodsCategory, {
      ...this.localeHeaders(),
      goodsCategoryId,
    }).pipe(
      map((response) => this.mapGoodsAttributes(response)),
    );
  }

  private mapGoodsAttributes(response: unknown): GoodsAttribute[] {
    return getResponseArray(response).map((item) => {
      const attribute = item as Record<string, unknown>;
      return {
        ...attribute,
        id: Number(attribute['id']),
        code: toDisplayString(attribute['code'], attribute['attributeCode'], ''),
        name: toDisplayString(attribute['name'], attribute['attributeName'], ''),
        dataType: (attribute['dataType'] ?? attribute['kieuDuLieu'] ?? 'TEXT') as GoodsAttribute['dataType'],
      } as GoodsAttribute;
    });
  }

  getAttributeValuesByGoods(id: number): Observable<GoodsAttributeValue[]> {
    return this.http.get<unknown>(null, apiDtnn.goods.attributeValues, { ...this.localeHeaders(), id }).pipe(
      map((response) => {
        return getResponseArray(response).map((item) => {
          const value = item as Record<string, unknown>;
          return {
            ...value,
            id: Number(value['id'] ?? value['valueId']),
            code: toDisplayString(value['code'], value['valueCode'], ''),
            attributeId: Number(value['attributeId']),
            label: toDisplayString(value['label'], value['valueLabel'], value['name'], ''),
            sortOrder: Number(value['sortOrder'] ?? 0),
            status: Number(value['status'] ?? 1),
          } as GoodsAttributeValue;
        });
      }),
    );
  }

  downloadAttachment(documentId: number): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.goods.attachmentDownload, {
      ...this.localeHeaders(),
      id: documentId,
      responseType: 'blob' as 'json',
    });
  }

  importExcel(file: File): Observable<unknown> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post(null, formData, apiDtnn.goods.import, this.context(GOODS_REQUEST_ID.IMPORT_EXCEL));
  }

  downloadTemplate(): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.goods.template, {
      ...this.context(GOODS_REQUEST_ID.IMPORT_EXCEL),
      responseType: 'blob' as 'json',
    });
  }

  exportExcel(): Observable<HttpResponse<Blob>> {
    return this.http.post<HttpResponse<Blob>, Record<string, never>>(null, {}, apiDtnn.goods.export, {
      ...this.context(GOODS_REQUEST_ID.EXPORT_EXCEL),
      responseType: 'blob',
      observe: 'response',
    });
  }
}
