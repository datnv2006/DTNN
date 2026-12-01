import { HttpClient, HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { SKIP_GLOBAL_LOADING } from '@core/global-loading.interceptor';
import { AppHttpApiService } from '@core/http-api.service';
import { map, type Observable } from 'rxjs';
import {
  MINISTRY_OPENING_STOCK_DEFAULT_DAYS,
  MINISTRY_OPENING_STOCK_REQUEST_ID as REQUEST_ID,
} from '../constants/ministry-opening-stock.const';
import type {
  OpeningStockDto,
  OpeningStockFilter,
  OpeningStockImportResult,
  OpeningStockPageResponse,
  OpeningStockParams,
} from '../dto/ministry-opening-stock.dto';
import { trimToNull, withDisplayLabels } from '../utils/ministry-opening-stock.util';

const ctx = (requestId: string) => new HttpContext().set(HttpApiService.REQUEST_ID, requestId);

/** Khung `SearchRequest<OpeningStockFilterRequest>`: `pagination.page` 1-based; bỏ `sorts` ⇒ BE sắp `id DESC`. */
const toSearchBody = (filter: OpeningStockFilter, page: number, pageSize: number) => ({
  filter: {
    keyword: trimToNull(filter.keyword),
    ministryId: filter.ministryId ?? null,
    warehouseId: filter.warehouseId ?? null,
    goodsCategoryId: filter.goodsCategoryId ?? null,
    goodsId: filter.goodsId ?? null,
    openingDateFrom: filter.openingDateFrom || null,
    openingDateTo: filter.openingDateTo || null,
  },
  pagination: { page, size: pageSize },
});

/**
 * API **Tồn kho ban đầu của Bộ/Ngành** (`/inventory/api/opening-stock/*`): danh sách, CRUD, tham số N/M, Excel.
 *
 * `providedIn: 'root'` vì popup (mở qua `CommonDialogService`) cũng inject service này; Store/Facade mới khai ở
 * `providers` của route.
 */
@Injectable({ providedIn: 'root' })
export class MinistryOpeningStockService {
  private readonly http = inject(AppHttpApiService);
  private readonly httpClient = inject(HttpClient);

  /** `page` 1-based (đúng quy ước `SearchRequest` của BE). */
  search(filter: OpeningStockFilter, page: number, pageSize: number): Observable<OpeningStockPageResponse> {
    const body = toSearchBody(filter, page, pageSize);
    return this.http
      .post<OpeningStockPageResponse, typeof body>(null, body, apiDtnn.ministryOpeningStock.search, {
        context: ctx(REQUEST_ID.SEARCH).set(SKIP_GLOBAL_LOADING, true),
      })
      .pipe(
        map((res) => ({
          content: (res?.content ?? []).map(withDisplayLabels),
          totalElements: res?.totalElements ?? 0,
          totalPages: res?.totalPages ?? 0,
          pageSize: res?.pageSize ?? pageSize,
        })),
      );
  }

  getById(id: number): Observable<OpeningStockDto> {
    return this.http.get<OpeningStockDto>(null, apiDtnn.ministryOpeningStock.byId, {
      context: ctx(REQUEST_ID.BY_ID),
      id,
    });
  }

  create(dto: OpeningStockDto): Observable<OpeningStockDto> {
    return this.http.post<OpeningStockDto, OpeningStockDto>(
      null,
      this.toPayload(dto),
      apiDtnn.ministryOpeningStock.create,
      { context: ctx(REQUEST_ID.CREATE) },
    );
  }

  update(dto: OpeningStockDto): Observable<OpeningStockDto> {
    return this.http.put<OpeningStockDto, OpeningStockDto>(
      null,
      this.toPayload(dto),
      apiDtnn.ministryOpeningStock.update,
      { context: ctx(REQUEST_ID.UPDATE) },
    );
  }

  /** Xóa cứng — BE chặn khi bản ghi đã quá hạn M ngày. */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.ministryOpeningStock.delete, {
      context: ctx(REQUEST_ID.DELETE),
      id,
    });
  }

  /** N (khoảng Thời điểm chốt) và M (hạn khóa Sửa/Xóa); thiếu ⇒ mặc định 7 như BE. */
  getParams(): Observable<OpeningStockParams> {
    return this.http
      .get<Partial<OpeningStockParams>>(null, apiDtnn.ministryOpeningStock.params, {
        context: ctx(REQUEST_ID.PARAMS).set(SKIP_GLOBAL_LOADING, true),
      })
      .pipe(
        map((res) => ({
          dateRangeDays: res?.dateRangeDays ?? MINISTRY_OPENING_STOCK_DEFAULT_DAYS,
          lockDays: res?.lockDays ?? MINISTRY_OPENING_STOCK_DEFAULT_DAYS,
        })),
      );
  }

  // ------------------------------------------------------------------ Excel

  /** Xuất toàn bộ kết quả lọc (BE không phân trang cho export). */
  exportList(filter: OpeningStockFilter): Observable<Blob> {
    return this.httpClient.post(apiDtnn.ministryOpeningStock.export, toSearchBody(filter, 1, 1), {
      responseType: 'blob',
      context: ctx(REQUEST_ID.EXPORT),
    });
  }

  downloadTemplate(): Observable<Blob> {
    return this.httpClient.get(apiDtnn.ministryOpeningStock.template, {
      responseType: 'blob',
      context: ctx(REQUEST_ID.TEMPLATE),
    });
  }

  /**
   * Multipart đi thẳng `HttpClient`: `AppHttpApiService` đặt sẵn `Content-Type: application/json`, gửi `FormData`
   * qua đó mất boundary (cùng lý do `StockCardService.uploadApprovalDocument`).
   */
  importFile(file: File): Observable<OpeningStockImportResult> {
    const formData = new FormData();
    formData.append('file', file, file.name);
    return this.httpClient
      .post<{ data?: OpeningStockImportResult } & Partial<OpeningStockImportResult>>(
        apiDtnn.ministryOpeningStock.import,
        formData,
        { context: ctx(REQUEST_ID.IMPORT) },
      )
      .pipe(map((res) => (res?.data ?? res) as OpeningStockImportResult));
  }

  /** Chỉ gửi các field BE lưu; Đơn vị tính / Giá trị / Ngày-người tạo do BE tự tính. */
  private toPayload(dto: OpeningStockDto): OpeningStockDto {
    return {
      id: dto.id ?? null,
      ministryId: dto.ministryId ?? null,
      openingDate: dto.openingDate ?? null,
      goodsCategoryId: dto.goodsCategoryId ?? null,
      goodsId: dto.goodsId ?? null,
      qty: dto.qty ?? null,
      unitPrice: dto.unitPrice ?? null,
      warehouseId: dto.warehouseId ?? null,
      note: trimToNull(dto.note),
    };
  }
}
