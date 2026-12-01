import { inject, Injectable } from '@angular/core';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { map, type Observable } from 'rxjs';
import type { MinistryApi } from '../../shared/ministry-api';
import { keywordOf, requestContext, searchBody, toAttachments, toBackendFiles } from '../../shared/ministry-mapping';
import { codeName } from '../../shared/ministry-options';
import type {
  MinistryFilter,
  MinistryImportOutcome,
  MinistryPage,
  MinistryRecord,
  MinistryRequest,
} from '../../shared/ministry.dto';
import { MINISTRY_IMPORT_REQUEST_ID as RID } from '../constants/ministry-import.const';
import type {
  MinistryImportDto,
  MinistryImportFilterBody,
  MinistryImportPageBody,
  MinistryImportRequestBody,
  MinistryImportResultBody,
} from '../dto/ministry-import.dto';

const toFilterBody = (f: MinistryFilter): MinistryImportFilterBody => ({
  keyword: keywordOf(f),
  ministryCode: f.ministryCode || null,
  goodsCategoryId: f.goodsCategoryId,
  goodsId: f.goodsId,
  warehouseId: f.warehouseId,
  method: f.method || null,
  importDateFrom: f.dateFrom,
  importDateTo: f.dateTo,
});

export const toRequestBody = (r: MinistryRequest): MinistryImportRequestBody => ({
  ministryCode: r.ministryCode,
  importDate: r.date,
  method: r.method,
  goodsCategoryId: r.goodsCategoryId,
  goodsId: r.goodsId,
  qty: r.qty,
  unitPrice: r.unitPrice,
  warehouseId: r.warehouseId,
  note: r.note,
  files: toBackendFiles(r.files),
});

/** Biên vào: DTO BE → mô hình chung (nhãn `Mã — Tên`). */
export const toImportRecord = (d: MinistryImportDto): MinistryRecord => ({
  id: d.id,
  ministryCode: d.ministryCode,
  ministryLabel: codeName(d.ministryCode, d.ministryName),
  date: d.importDate,
  method: d.method,
  methodLabel: codeName(d.method, d.methodName),
  goodsCategoryId: d.goodsCategoryId,
  categoryLabel: codeName(d.goodsCategoryCode, d.goodsCategoryName),
  goodsId: d.goodsId,
  goodsLabel: codeName(d.goodsCode, d.goodsName),
  uom: d.uom ?? '',
  qty: d.qty,
  unitPrice: d.unitPrice,
  amount: d.amount,
  warehouseId: d.warehouseId,
  warehouseLabel: codeName(d.warehouseCode, d.warehouseName),
  note: d.note,
  files: toAttachments(d.files),
  locked: d.locked,
  createdAt: d.createdAt,
  createdBy: d.createdBy,
  updatedAt: d.updatedAt,
  updatedBy: d.updatedBy,
});

/** Chỉ gọi HTTP, không giữ state, không toast. */
@Injectable({ providedIn: 'root' })
export class MinistryImportService implements MinistryApi {
  private readonly http = inject(AppHttpApiService);

  /** `page` đếm từ 1 (BE). Tìm kiếm bật BlockUI toàn trang (Rule §11.12). */
  search(filter: MinistryFilter, page: number, size: number): Observable<MinistryPage> {
    const body = searchBody(toFilterBody(filter), page, size);
    return this.http
      .post<MinistryImportPageBody, typeof body>(null, body, apiDtnn.ministryImport.search, {
        context: requestContext(RID.SEARCH),
      })
      .pipe(
        map((res) => ({ content: (res?.content ?? []).map(toImportRecord), totalElements: res?.totalElements ?? 0 })),
      );
  }

  getById(id: number): Observable<MinistryRecord> {
    return this.http
      .get<MinistryImportDto>(null, apiDtnn.ministryImport.byId, { id, context: requestContext(RID.BY_ID) })
      .pipe(map(toImportRecord));
  }

  create(body: MinistryRequest): Observable<MinistryRecord> {
    return this.http
      .post<MinistryImportDto, MinistryImportRequestBody>(null, toRequestBody(body), apiDtnn.ministryImport.create, {
        context: requestContext(RID.CREATE),
      })
      .pipe(map(toImportRecord));
  }

  update(id: number, body: MinistryRequest): Observable<MinistryRecord> {
    return this.http
      .put<MinistryImportDto, MinistryImportRequestBody>(null, toRequestBody(body), apiDtnn.ministryImport.byId, {
        id,
        context: requestContext(RID.UPDATE),
      })
      .pipe(map(toImportRecord));
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.ministryImport.byId, { id, context: requestContext(RID.DELETE) });
  }

  exportList(filter: MinistryFilter): Observable<Blob> {
    return this.http.post<Blob, MinistryImportFilterBody>(null, toFilterBody(filter), apiDtnn.ministryImport.export, {
      context: requestContext(RID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }

  downloadTemplate(): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.ministryImport.template, {
      context: requestContext(RID.TEMPLATE),
      responseType: 'blob' as 'json',
    });
  }

  importFile(file: File): Observable<MinistryImportOutcome> {
    const form = new FormData();
    form.append('file', file, file.name);
    return this.http
      .post<MinistryImportResultBody, FormData>(null, form, apiDtnn.ministryImport.importFile, {
        context: requestContext(RID.IMPORT_FILE),
      })
      .pipe(
        map((r) => ({
          total: r.total,
          success: r.imported,
          failed: r.failed,
          fileName: r.fileName,
          fileBase64: r.errorFileBase64,
        })),
      );
  }
}
