import { HttpClient, HttpContext, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import { AppHttpApiService } from '@core/http-api.service';
import { TranslateService } from '@ngx-translate/core';
import { map, type Observable, shareReplay } from 'rxjs';
import type {
  BinCardOption,
  BinCardPageResponse,
  BinCardPagingParams,
  BinCardSubmitRequest,
} from '../dto/bin-card-common.dto';
import { BIN_CARD_API, BIN_CARD_REQUEST_ID, BIN_CARD_UOM_TYPE } from '../constants/bin-card.const';
import type {
  BinCardLine,
  BinCardPrintInfo,
  BinCardRecord,
  BinCardRequest,
  BinCardSearchCriteria,
  BinCardSummary,
} from '../dto/bin-card.dto';

/** Bản ghi thô của backend — `id` do FE gắn thêm. */
type BinCardApiRow = Omit<BinCardRecord, 'id' | 'lines'> & { lines?: BinCardLine[] | null };

const normalizeText = (value?: string | null): string | null => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : null;
};

const normalizeRecord = (row: BinCardApiRow): BinCardRecord => ({
  ...row,
  id: row.stockCardId,
  lines: row.lines ?? [],
});

const toFilter = (criteria: BinCardSearchCriteria) => ({
  goodsCategoryId: criteria.goodsCategoryId ?? null,
  keyword: normalizeText(criteria.keyword),
  goodsName: normalizeText(criteria.goodsName),
  voucherDirection: criteria.voucherDirection ?? null,
  voucherNo: normalizeText(criteria.voucherNo),
  approvalStatus: criteria.approvalStatus ?? null,
  cardDateFrom: criteria.cardDateFrom ?? null,
  cardDateTo: criteria.cardDateTo ?? null,
});

/**
 * API Thẻ kho (`/inventory/api/bin-card/*`).
 *
 * Thẻ do hệ thống tổng hợp từ phiếu; màn chỉ cập nhật Diễn giải (`update`) — Bảng chi tiết + các ô theo phiếu
 * backend trả kèm bản ghi.
 */
@Injectable()
export class BinCardService {
  private readonly http = inject(AppHttpApiService);
  private readonly httpClient = inject(HttpClient);
  private readonly translate = inject(TranslateService);

  private uomCache$?: Observable<BinCardOption[]>;

  /**
   * Gắn `Accept-Language` theo ngôn ngữ GIAO DIỆN — cùng cách `goods.service.ts` / `endpoint-config.service.ts`.
   * `app-interceptor.ts` (vendored) chỉ gắn header ở nhánh làm mới token, nên thiếu dòng này thì thông báo của backend
   * (lỗi, lý do bỏ qua khi Tổng hợp thẻ) ra theo ngôn ngữ TRÌNH DUYỆT — trình duyệt tiếng Anh là ra tiếng Anh.
   */
  private ctx(requestId: string) {
    return {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, requestId),
      headers: new HttpHeaders({ 'Accept-Language': this.translate.currentLang || 'vi' }),
    };
  }

  search(params: BinCardSearchCriteria & BinCardPagingParams): Observable<BinCardPageResponse<BinCardRecord>> {
    const body = {
      filter: toFilter(params),
      pagination: { page: params.page, size: params.pageSize },
      sorts: [{ field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() }],
    };
    return this.http
      .post<BinCardPageResponse<BinCardApiRow>, typeof body>(
        null,
        body,
        BIN_CARD_API.search,
        this.ctx(BIN_CARD_REQUEST_ID.SEARCH),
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

  getById(id: number): Observable<BinCardRecord> {
    return this.http
      .get<BinCardApiRow>(null, BIN_CARD_API.byId, { ...this.ctx(BIN_CARD_REQUEST_ID.BY_ID), id })
      .pipe(map(normalizeRecord));
  }

  update(data: BinCardRequest): Observable<BinCardRecord> {
    return this.http
      .put<BinCardApiRow, BinCardRequest>(
        null,
        this.toPayload(data),
        BIN_CARD_API.update,
        this.ctx(BIN_CARD_REQUEST_ID.UPDATE),
      )
      .pipe(map(normalizeRecord));
  }

  /** Xuất đúng trang đang xem: cùng filter + page/size/sort với `search`. */
  exportList(params: BinCardSearchCriteria & BinCardPagingParams): Observable<Blob> {
    const body = {
      filter: toFilter(params),
      pagination: { page: params.page, size: params.pageSize },
      sorts: [{ field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() }],
    };
    return this.http.post<Blob, typeof body>(null, body, BIN_CARD_API.export, {
      ...this.ctx(BIN_CARD_REQUEST_ID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }

  /** Tổng hợp thẻ theo Loại hàng của màn. */
  summarize(goodsCategoryId: number | null): Observable<BinCardSummary> {
    return this.http
      .post<BinCardSummary, Record<string, never>>(null, {}, BIN_CARD_API.summarize, {
        ...this.ctx(BIN_CARD_REQUEST_ID.SUMMARIZE),
        goodsCategoryId: goodsCategoryId ?? '',
      })
      .pipe(map((res) => ({ createdVoucherNos: res?.createdVoucherNos ?? [], skipped: res?.skipped ?? [] })));
  }

  /** Mã QHNS + Thủ kho của Ngăn/Lô — nguồn bản in khi thẻ chưa lưu. */
  printInfo(warehouseId: number): Observable<BinCardPrintInfo> {
    return this.http
      .get<BinCardPrintInfo>(null, BIN_CARD_API.printInfo, { ...this.ctx(BIN_CARD_REQUEST_ID.PRINT_INFO), warehouseId })
      .pipe(map((info) => info ?? {}));
  }

  /**
   * Văn bản S21-H dạng PDF — bản đã lưu lúc gửi duyệt nếu có, không thì backend sinh từ dữ liệu hiện tại.
   * Tắt toast lỗi toàn cục: chưa có mẫu in thì popup xem văn bản tự rơi về bản dựng HTML, hiện toast đỏ
   * trong khi văn bản vẫn hiển thị là báo lỗi nhầm.
   */
  render(id: number): Observable<Blob> {
    return this.http.get<Blob>(null, BIN_CARD_API.render, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, BIN_CARD_REQUEST_ID.RENDER).set(SKIP_ERROR_TOAST, true),
      id,
      responseType: 'blob' as 'json',
    });
  }

  /** ĐVT đang hiệu lực (AP_DOMAIN TYPE=UOM) — value là MÃ, đúng cột `STOCK_LEDGER.UOM`. */
  uomOptions(): Observable<BinCardOption[]> {
    if (!this.uomCache$) {
      this.uomCache$ = this.http
        .get<Array<{ code: string; name: string }>>(null, apiDtnn.apDomain.byTypeActive, {
          ...this.ctx(BIN_CARD_REQUEST_ID.UOM),
          type: BIN_CARD_UOM_TYPE,
        })
        .pipe(
          map((rows) => (rows ?? []).map((row) => ({ value: row.code, label: row.name || row.code }))),
          shareReplay({ bufferSize: 1, refCount: false }),
        );
    }
    return this.uomCache$;
  }

  /**
   * `DuThao` → `ChoDuyet` (nội bộ) hoặc `DaDuyet` (bên ngoài, đủ Số văn bản + Ngày phê duyệt + tệp).
   * `documentIds` bắt buộc khi `signSubmitMode=EXTERNAL` — id trả về từ {@link uploadApprovalDocument}.
   */
  submit(id: number, data: BinCardSubmitRequest, documentIds?: number[]): Observable<BinCardRecord> {
    const body = {
      signSubmitMode: data.signSubmitMode,
      extApprovalNo: normalizeText(data.extApprovalNo),
      extApprovalDate: data.extApprovalDate ?? null,
      documentIds: documentIds ?? null,
    };
    return this.http
      .put<BinCardApiRow, typeof body>(null, body, BIN_CARD_API.submit, {
        ...this.ctx(BIN_CARD_REQUEST_ID.SUBMIT),
        id,
      })
      .pipe(map(normalizeRecord));
  }

  /**
   * Upload văn bản phê duyệt (trình duyệt bên ngoài) — trả về `documentId` để gắn vào `submit()`.
   * Đi thẳng `HttpClient` (multipart): `AppHttpApiService` đặt sẵn `Content-Type: application/json`,
   * gửi `FormData` qua đó sẽ mất boundary, backend nhận rỗng.
   */
  uploadApprovalDocument(file: File): Observable<number> {
    const formData = new FormData();
    formData.append(
      'document',
      new Blob([JSON.stringify({ documentName: file.name, documentType: 'EXTERNAL_APPROVAL' })], {
        type: 'application/json',
      }),
    );
    formData.append('files', file, file.name);
    return this.httpClient
      .post<{ data?: { documentId?: number } }>(BIN_CARD_API.documentUpload, formData, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, BIN_CARD_REQUEST_ID.UPLOAD_DOCUMENT),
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
  approve(id: number, pin: string): Observable<BinCardRecord> {
    const body = { pin };
    return this.http
      .put<BinCardApiRow, typeof body>(null, body, BIN_CARD_API.approve, {
        ...this.ctx(BIN_CARD_REQUEST_ID.APPROVE),
        id,
      })
      .pipe(map(normalizeRecord));
  }

  /** `ChoDuyet` → `TuChoi`. Lý do bắt buộc — không cho sửa lại sau khi Từ chối. */
  reject(id: number, reason: string): Observable<BinCardRecord> {
    const body = { reason: reason.trim() };
    return this.http
      .put<BinCardApiRow, typeof body>(null, body, BIN_CARD_API.reject, {
        ...this.ctx(BIN_CARD_REQUEST_ID.REJECT),
        id,
      })
      .pipe(map(normalizeRecord));
  }

  /** `DaDuyet` → `DaHuy`. Lý do bắt buộc. */
  cancel(id: number, reason: string): Observable<BinCardRecord> {
    const body = { reason: reason.trim() };
    return this.http
      .put<BinCardApiRow, typeof body>(null, body, BIN_CARD_API.cancel, {
        ...this.ctx(BIN_CARD_REQUEST_ID.CANCEL),
        id,
      })
      .pipe(map(normalizeRecord));
  }

  private toPayload(data: BinCardRequest): BinCardRequest {
    return { ...data, description: normalizeText(data.description) };
  }
}
