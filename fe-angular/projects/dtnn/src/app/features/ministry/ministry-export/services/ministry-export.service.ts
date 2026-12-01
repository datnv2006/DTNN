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
import { MINISTRY_EXPORT_REQUEST_ID as RID } from '../constants/ministry-export.const';
import type {
  MinistryExportDto,
  MinistryExportFilterBody,
  MinistryExportImportResultBody,
  MinistryExportPageBody,
  MinistryExportRequestBody,
} from '../dto/ministry-export.dto';

const toFilterBody = (f: MinistryFilter): MinistryExportFilterBody => ({
  keyword: keywordOf(f),
  ministryCode: f.ministryCode || null,
  goodsCategoryId: f.goodsCategoryId,
  goodsId: f.goodsId,
  warehouseId: f.warehouseId,
  method: f.method || null,
  dateFrom: f.dateFrom,
  dateTo: f.dateTo,
});

/** BE kiểm Danh mục thuộc Bộ và Tên hàng thuộc Danh mục nên `goodsCategoryId` bắt buộc. */
export const toRequestBody = (r: MinistryRequest): MinistryExportRequestBody => ({
  ministryCode: r.ministryCode,
  movementDate: r.date,
  method: r.method,
  goodsCategoryId: r.goodsCategoryId,
  goodsId: r.goodsId,
  warehouseId: r.warehouseId,
  qty: r.qty,
  unitPrice: r.unitPrice,
  description: r.note,
  files: toBackendFiles(r.files),
});

/** Biên vào: DTO BE → mô hình chung. Nhãn danh mục BE đã dựng sẵn `Mã — Tên`. */
export const toExportRecord = (d: MinistryExportDto): MinistryRecord => ({
  id: d.movementId,
  ministryCode: d.ministryCode,
  ministryLabel: codeName(d.ministryCode, d.ministryName),
  date: d.movementDate,
  method: d.method,
  methodLabel: codeName(d.method, d.methodName),
  goodsCategoryId: d.goodsCategoryId,
  categoryLabel: d.goodsCategoryLabel ?? '',
  goodsId: d.goodsId,
  goodsLabel: d.goodsLabel ?? '',
  uom: d.uom ?? '',
  qty: d.qty,
  unitPrice: d.unitPrice,
  amount: d.amount,
  warehouseId: d.warehouseId,
  warehouseLabel: d.warehouseLabel ?? '',
  note: d.description,
  files: toAttachments(d.files),
  locked: d.locked,
  createdAt: d.createdAt,
  createdBy: d.createdBy,
  updatedAt: d.updatedAt,
  updatedBy: d.updatedBy,
});

/**
 * Chỉ gọi HTTP, không giữ state, không toast. Lỗi nghiệp vụ của BE (vượt tồn kho, quá hạn M ngày…)
 * hiện bằng toast của interceptor — không tắt toast để tự dựng popup riêng.
 */
@Injectable({ providedIn: 'root' })
export class MinistryExportService implements MinistryApi {
  private readonly http = inject(AppHttpApiService);

  /** `page` đếm từ 1 (BE). Tìm kiếm bật BlockUI toàn trang (Rule §11.12). */
  search(filter: MinistryFilter, page: number, size: number): Observable<MinistryPage> {
    const body = searchBody(toFilterBody(filter), page, size);
    return this.http
      .post<MinistryExportPageBody, typeof body>(null, body, apiDtnn.ministryExport.search, {
        context: requestContext(RID.SEARCH),
      })
      .pipe(
        map((res) => ({ content: (res?.content ?? []).map(toExportRecord), totalElements: res?.totalElements ?? 0 })),
      );
  }

  getById(id: number): Observable<MinistryRecord> {
    return this.http
      .get<MinistryExportDto>(null, apiDtnn.ministryExport.byId, { id, context: requestContext(RID.BY_ID) })
      .pipe(map(toExportRecord));
  }

  create(body: MinistryRequest): Observable<MinistryRecord> {
    return this.http
      .post<MinistryExportDto, MinistryExportRequestBody>(null, toRequestBody(body), apiDtnn.ministryExport.create, {
        context: requestContext(RID.CREATE),
      })
      .pipe(map(toExportRecord));
  }

  update(id: number, body: MinistryRequest): Observable<MinistryRecord> {
    return this.http
      .put<MinistryExportDto, MinistryExportRequestBody>(null, toRequestBody(body), apiDtnn.ministryExport.byId, {
        id,
        context: requestContext(RID.UPDATE),
      })
      .pipe(map(toExportRecord));
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.ministryExport.byId, { id, context: requestContext(RID.DELETE) });
  }

  exportList(filter: MinistryFilter): Observable<Blob> {
    return this.http.post<Blob, MinistryExportFilterBody>(null, toFilterBody(filter), apiDtnn.ministryExport.export, {
      context: requestContext(RID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }

  downloadTemplate(): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.ministryExport.template, {
      context: requestContext(RID.TEMPLATE),
      responseType: 'blob' as 'json',
    });
  }

  importFile(file: File): Observable<MinistryImportOutcome> {
    const form = new FormData();
    form.append('file', file, file.name);
    return this.http
      .post<MinistryExportImportResultBody, FormData>(null, form, apiDtnn.ministryExport.importFile, {
        context: requestContext(RID.IMPORT),
      })
      .pipe(
        map((r) => ({
          total: r.total,
          success: r.success,
          failed: r.failed,
          fileName: r.fileName ?? r.resultFileName ?? null,
          fileBase64: r.resultFileBase64,
        })),
      );
  }
}
