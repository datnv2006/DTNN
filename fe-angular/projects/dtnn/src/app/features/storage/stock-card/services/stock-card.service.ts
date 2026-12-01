import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { map, type Observable, shareReplay } from 'rxjs';
import type {
  StockCardOption,
  StockCardPageResponse,
  StockCardPagingParams,
  StockCardSubmitRequest,
} from '../dto/stock-card-common.dto';
import {
  STOCK_CARD_API,
  STOCK_CARD_APPROVAL_DOCUMENT_TYPE,
  STOCK_CARD_REQUEST_ID,
  STOCK_CARD_UOM_TYPE,
} from '../constants/stock-card.const';
import type {
  StockCardRecord,
  StockCardRequest,
  StockCardSearchCriteria,
  StockLedgerLine,
} from '../dto/stock-card.dto';

/** Bản ghi thô của backend — `id` do FE gắn thêm. */
type StockCardApiRow = Omit<StockCardRecord, 'id' | 'lines'> & { lines?: StockLedgerLine[] | null };

const normalizeText = (value?: string | null): string | null => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : null;
};

const normalizeRecord = (row: StockCardApiRow): StockCardRecord => ({
  ...row,
  id: row.stockCardId,
  lines: row.lines ?? [],
});

const toFilter = (criteria: StockCardSearchCriteria) => ({
  goodsCategoryId: criteria.goodsCategoryId ?? null,
  keyword: normalizeText(criteria.keyword),
  goodsName: normalizeText(criteria.goodsName),
  siteId: criteria.siteId ?? null,
  buildingId: criteria.buildingId ?? null,
  approvalStatus: criteria.approvalStatus ?? null,
  cutoffFrom: criteria.cutoffFrom ?? null,
  cutoffTo: criteria.cutoffTo ?? null,
});

/**
 * API Thẻ kiểm kê (`/inventory/api/stock-card/*`).
 *
 * Lưới "Bảng chi tiết": xem trước qua `lotStock()`; create/update chỉ gửi số thực tế trong `lines` —
 * backend tự lấy danh sách hàng + tồn hệ thống và ghi cùng transaction.
 */
@Injectable()
export class StockCardService {
  private readonly http = inject(AppHttpApiService);
  private readonly httpClient = inject(HttpClient);

  private uomCache$?: Observable<StockCardOption[]>;

  private ctx(requestId: string) {
    return { context: new HttpContext().set(HttpApiService.REQUEST_ID, requestId) };
  }

  search(params: StockCardSearchCriteria & StockCardPagingParams): Observable<StockCardPageResponse<StockCardRecord>> {
    const body = {
      filter: toFilter(params),
      pagination: { page: params.page, size: params.pageSize },
      sorts: [{ field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() }],
    };
    return this.http
      .post<StockCardPageResponse<StockCardApiRow>, typeof body>(
        null,
        body,
        STOCK_CARD_API.search,
        this.ctx(STOCK_CARD_REQUEST_ID.SEARCH),
      )
      .pipe(
        map((res) => ({
          content: (res?.content ?? []).map(normalizeRecord),
          totalElements: res?.totalElements ?? 0,
          totalPages: res?.totalPages ?? 0,
          pageSize: res?.pageSize ?? params.pageSize,
        })),
      );
  }

  getById(id: number): Observable<StockCardRecord> {
    return this.http
      .get<StockCardApiRow>(null, STOCK_CARD_API.byId, { ...this.ctx(STOCK_CARD_REQUEST_ID.BY_ID), id })
      .pipe(map(normalizeRecord));
  }

  create(data: StockCardRequest): Observable<StockCardRecord> {
    return this.http
      .post<StockCardApiRow, StockCardRequest>(
        null,
        this.toPayload(data),
        STOCK_CARD_API.create,
        this.ctx(STOCK_CARD_REQUEST_ID.CREATE),
      )
      .pipe(map(normalizeRecord));
  }

  update(data: StockCardRequest): Observable<StockCardRecord> {
    return this.http
      .put<StockCardApiRow, StockCardRequest>(
        null,
        this.toPayload(data),
        STOCK_CARD_API.update,
        this.ctx(STOCK_CARD_REQUEST_ID.UPDATE),
      )
      .pipe(map(normalizeRecord));
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, STOCK_CARD_API.delete, { ...this.ctx(STOCK_CARD_REQUEST_ID.DELETE), id });
  }

  /** Xóa hàng loạt — BE chặn toàn bộ batch nếu có một dòng không phải Dự thảo (validate 1 lần, không xóa lẻ). */
  deleteMany(ids: number[]): Observable<void> {
    return this.http.delete<void>(null, STOCK_CARD_API.deleteMany, {
      ...this.ctx(STOCK_CARD_REQUEST_ID.DELETE_MANY),
      body: ids,
    });
  }

  /** Xuất đúng trang đang xem: cùng filter + page/size/sort với `search`. */
  exportList(params: StockCardSearchCriteria & StockCardPagingParams): Observable<Blob> {
    const body = {
      filter: toFilter(params),
      pagination: { page: params.page, size: params.pageSize },
      sorts: [{ field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() }],
    };
    return this.http.post<Blob, typeof body>(null, body, STOCK_CARD_API.export, {
      ...this.ctx(STOCK_CARD_REQUEST_ID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }

  /** ĐVT đang hiệu lực (AP_DOMAIN TYPE=UOM) — value là MÃ, đúng cột `STOCK_LEDGER.UOM`. */
  uomOptions(): Observable<StockCardOption[]> {
    if (!this.uomCache$) {
      this.uomCache$ = this.http
        .get<Array<{ code: string; name: string }>>(null, apiDtnn.apDomain.byTypeActive, {
          ...this.ctx(STOCK_CARD_REQUEST_ID.UOM),
          type: STOCK_CARD_UOM_TYPE,
        })
        .pipe(
          map((rows) => (rows ?? []).map((row) => ({ value: row.code, label: row.name || row.code }))),
          shareReplay({ bufferSize: 1, refCount: false }),
        );
    }
    return this.uomCache$;
  }

  /**
   * Đơn giá đang có tồn tại Ngăn/Lô (`warehouseId`) của Loại hàng — nguồn ô Đơn giá. Không phụ thuộc
   * Thời điểm kiểm kê (spec: đổi Thời điểm chỉ nạp lại Bảng chi tiết).
   */
  lotPrices(warehouseId: number, goodsCategoryId: number): Observable<number[]> {
    return this.http
      .get<number[]>(null, STOCK_CARD_API.lotPrices, {
        ...this.ctx(STOCK_CARD_REQUEST_ID.LOT_PRICES),
        warehouseId,
        goodsCategoryId,
      })
      .pipe(map((rows) => rows ?? []));
  }

  /**
   * Hàng tồn tại Ngăn/Lô theo Loại hàng + các Đơn giá (mỗi mặt hàng × đơn giá một dòng), kèm tồn hệ thống = Σ phiếu
   * nhập − Σ phiếu xuất đã duyệt có thời điểm duyệt ≤ `cutoffTime` — backend ghi đúng các dòng này khi lưu.
   * `cutoffTime` = `yyyy-MM-ddTHH:mm:ss` giờ địa phương (không gửi `+07:00`: dấu `+` trên query string bị đọc thành dấu cách).
   */
  lotStock(
    warehouseId: number,
    goodsCategoryId: number,
    unitPrices: number[],
    cutoffTime: string,
  ): Observable<StockLedgerLine[]> {
    return this.http
      .get<StockLedgerLine[]>(null, STOCK_CARD_API.lotStock, {
        ...this.ctx(STOCK_CARD_REQUEST_ID.LOT_STOCK),
        warehouseId,
        goodsCategoryId,
        unitPrices: unitPrices.join(','),
        cutoffTime,
      })
      .pipe(map((rows) => rows ?? []));
  }

  /**
   * `DuThao` → `ChoDuyet` (nội bộ) hoặc `DaDuyet` (bên ngoài, đủ Số văn bản + Ngày phê duyệt + tệp).
   * `documentIds` bắt buộc khi `signSubmitMode=EXTERNAL` — id trả về từ {@link uploadApprovalDocument}.
   */
  submit(id: number, data: StockCardSubmitRequest, documentIds?: number[]): Observable<StockCardRecord> {
    const body = {
      signSubmitMode: data.signSubmitMode,
      extApprovalNo: normalizeText(data.extApprovalNo),
      extApprovalDate: data.extApprovalDate ?? null,
      documentIds: documentIds ?? null,
    };
    return this.http
      .put<StockCardApiRow, typeof body>(null, body, STOCK_CARD_API.submit, {
        ...this.ctx(STOCK_CARD_REQUEST_ID.SUBMIT),
        id,
      })
      .pipe(map(normalizeRecord));
  }

  /**
   * Upload văn bản phê duyệt (trình duyệt bên ngoài) — trả về `documentId` để gắn vào `submit()`.
   * Đi thẳng `HttpClient` (multipart): `AppHttpApiService` đặt sẵn `Content-Type: application/json`,
   * gửi `FormData` qua đó sẽ mất boundary, backend nhận rỗng (cùng lý do `doc-lookup.service.ts`).
   */
  uploadApprovalDocument(file: File): Observable<number> {
    const formData = new FormData();
    formData.append(
      'document',
      new Blob([JSON.stringify({ documentName: file.name, documentType: STOCK_CARD_APPROVAL_DOCUMENT_TYPE })], {
        type: 'application/json',
      }),
    );
    formData.append('files', file, file.name);
    return this.httpClient
      .post<{ data?: { documentId?: number } }>(STOCK_CARD_API.documentUpload, formData, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, STOCK_CARD_REQUEST_ID.UPLOAD_DOCUMENT),
      })
      .pipe(
        map((res) => {
          const documentId = (res?.data ?? (res as { documentId?: number }))?.documentId;
          if (documentId == null) {
            throw new Error('Upload văn bản phê duyệt không trả về documentId.');
          }
          return documentId;
        }),
      );
  }

  /** `ChoDuyet` → `DaDuyet`. PIN chỉ validate không rỗng, không lưu (mock ký số ở FE). */
  approve(id: number, pin: string): Observable<StockCardRecord> {
    const body = { pin };
    return this.http
      .put<StockCardApiRow, typeof body>(null, body, STOCK_CARD_API.approve, {
        ...this.ctx(STOCK_CARD_REQUEST_ID.APPROVE),
        id,
      })
      .pipe(map(normalizeRecord));
  }

  /** `ChoDuyet` → `TuChoi`. Lý do bắt buộc — không cho sửa lại sau khi Từ chối. */
  reject(id: number, reason: string): Observable<StockCardRecord> {
    const body = { reason: reason.trim() };
    return this.http
      .put<StockCardApiRow, typeof body>(null, body, STOCK_CARD_API.reject, {
        ...this.ctx(STOCK_CARD_REQUEST_ID.REJECT),
        id,
      })
      .pipe(map(normalizeRecord));
  }

  /** `DaDuyet` → `DaHuy`. Lý do bắt buộc. */
  cancel(id: number, reason: string): Observable<StockCardRecord> {
    const body = { reason: reason.trim() };
    return this.http
      .put<StockCardApiRow, typeof body>(null, body, STOCK_CARD_API.cancel, {
        ...this.ctx(STOCK_CARD_REQUEST_ID.CANCEL),
        id,
      })
      .pipe(map(normalizeRecord));
  }

  private toPayload(data: StockCardRequest): StockCardRequest {
    return { ...data, description: normalizeText(data.description) };
  }
}
