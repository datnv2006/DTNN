import { HttpContext, HttpHeaders } from '@angular/common/http';
import { Injectable, Injector, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { TranslateService } from '@ngx-translate/core';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import { ToastService } from '@cdtnn-core/ui';
import type { DecisionTree, FinishCheck } from '@components/process-tree/dto/process-tree.dto';
import { DocType } from '@features/category/doc-type/dto/doc-type.dto';
import { DocTypeService } from '@features/category/doc-type/services/doc-type.service';
import { catchError, map, Observable, of, tap, type Subscriber, throwError } from 'rxjs';

import {
  DocHeaderDto,
  type DocPreviewContent,
  type DocPreviewContentRequest,
  DocHeaderPageResponse,
  DocHeaderSearchParams,
  DocRefLinkDto,
  DocSubmitRequest,
  WfDefinition,
} from '../dto/document-dynamic.dto';
import { type DocApprovalMethods, toApprovalMethods } from '../dto/doc-approval-methods.dto';
import { backendErrorMessage } from '../utils/backend-error-message.util';
import type { DocLookupResult } from '../utils/doc-lookup.util';
import { DocumentSavedNotifier } from './document-saved-notifier.service';

/** Kết quả `POST /file/upload` (StoredObject của fis-file) — chỉ các trường form dùng. */
export interface UploadedFile {
  key: string;
  fullKey?: string;
  originalFilename?: string;
  size?: number;
  contentType?: string;
}

/** Ngữ cảnh một phiếu để lấy / kiểm tra serial (Xuất hàng theo serial). */
export interface SerialContext {
  code: string;
  gridKey: string;
  warehouseId?: number | null;
  goodsId?: number | null;
  required?: number | null;
  voucherNo?: string | null;
  excludeDocHeaderId?: number | null;
}

/** Serial còn trong kho; `usedBy` = số chứng từ đã dùng serial này ở phiếu khác. */
export interface StockSerial {
  serialNo: string;
  goodsCode?: string | null;
  goodsName?: string | null;
  usedBy?: string | null;
}

/** File serial hợp lệ (`POST /business-minutes/serial-import`). */
export interface SerialImportResult {
  rows: { serialNo: string; goodsCode?: string | null; compartmentCode?: string | null; lotCode?: string | null }[];
}

/** Kết quả đọc Excel nhập lưới (`POST /business-minutes/grid-import`). */
export interface GridImportResult {
  /** Mỗi dòng `FIELD_KEY → chữ` của cột lưới nhận ra được; ô trống không có khoá. */
  rows: Record<string, string>[];
  /** Tiêu đề cột trong tệp không khớp cột lưới nào — bị bỏ qua. */
  ignoredColumns: string[];
}

/**
 * Một lựa chọn của ô chọn. `parentId` / `selectable` / `level` / `selectGroup` chỉ có khi nguồn SQL khai cột PARENT_ID /
 * SELECTABLE / WH_LEVEL / SELECT_GROUP (ô cây, vd vị trí lưu kho) — mất các trường này thì cây thành danh sách phẳng;
 * `selectGroup` ⇒ ô cây nhiều lựa chọn chỉ cho chọn trong MỘT nhóm.
 */
type FieldOption = {
  label: string;
  value: string;
  parentId?: string | null;
  selectable?: boolean | null;
  level?: string | null;
  selectGroup?: string;
  /** Dòng phụ của gợi ý (cột SQL `DESCRIPTION`), cũng được tính khi tìm. */
  description?: string | null;
  /** Sắc thái hiển thị của giá trị (cột SQL `TONE`: SUCCESS / DANGER / WARN / INFO, xem `toneTextClass`) — vd Đạt xanh, Không đạt đỏ. */
  tone?: string;
};

interface FieldOptionsBatchItem {
  fieldKey: string;
  gridKey: string | null;
  params: Record<string, string>;
}

/** Một phần tử của `POST /field-options/batch`, cùng thứ tự với item gửi lên. */
interface FieldOptionsBatchResult {
  fieldKey: string;
  gridKey?: string | null;
  options?: {
    value: string;
    label?: string;
    description?: string | null;
    parentId?: string | null;
    selectable?: boolean | null;
    level?: string | null;
    selectGroup?: string | null;
    tone?: string | null;
  }[];
  error?: string | null;
}

/** Lựa chọn BE trả ⇒ FieldOption; trường tuỳ chọn chỉ thêm khi có — ô SELECT thường giữ nguyên hình dạng cũ. */
function toFieldOption(r: NonNullable<FieldOptionsBatchResult['options']>[number]): FieldOption {
  const option: FieldOption = { value: r.value, label: r.label ?? r.value };
  if (r.description != null) {
    option.description = r.description;
  }
  if (r.parentId != null) {
    option.parentId = r.parentId;
  }
  if (r.selectable != null) {
    option.selectable = r.selectable;
  }
  if (r.level != null) {
    option.level = r.level;
  }
  if (r.selectGroup) {
    option.selectGroup = r.selectGroup;
  }
  if (r.tone) {
    option.tone = r.tone;
  }
  return option;
}

interface PendingFieldOptions {
  code: string;
  item: FieldOptionsBatchItem;
  subscriber: Subscriber<FieldOption[]>;
}

/** Khớp `MAX_BATCH_ITEMS` của DocFieldOptionService (BE). */
const FIELD_OPTIONS_BATCH_SIZE = 100;

@Injectable({
  providedIn: 'root',
})
export class DocumentDynamicService {
  private readonly http = inject(AppHttpApiService);
  private readonly docTypeService = inject(DocTypeService);
  private readonly savedNotifier = inject(DocumentSavedNotifier);
  private readonly translate = inject(TranslateService, { optional: true });
  /** Lấy `ToastService` lười (chỉ khi có lỗi) — không bắt mọi nơi dựng service này phải có MessageService. */
  private readonly injector = inject(Injector);
  private readonly pendingFieldOptions: PendingFieldOptions[] = [];
  private fieldOptionsFlushScheduled = false;

  /**
   * `Accept-Language` theo ngôn ngữ GIAO DIỆN — cùng cách `endpoint-config.service.ts` / `bin-card.service.ts`.
   * `app-interceptor.ts` (VENDORED) chỉ gắn header ở nhánh làm mới token, request thường đi theo ngôn ngữ TRÌNH DUYỆT
   * ⇒ trình duyệt tiếng Anh thì lỗi kiểm tra của BE ra tiếng Anh dù giao diện tiếng Việt (PM-747).
   */
  private langHeaders(): HttpHeaders {
    return new HttpHeaders({ 'Accept-Language': this.translate?.getCurrentLang() || 'vi' });
  }

  /**
   * Tìm kiếm danh sách chứng từ từ config-engine-service (bảng DOC_HEADER)
   */
  searchDocuments(params: DocHeaderSearchParams): Observable<DocHeaderPageResponse> {
    const body = {
      ...this.buildListQuery(params),
      pagination: {
        page: params.page,
        size: params.pageSize,
      },
    };

    return this.http
      .post<DocHeaderPageResponse, typeof body>(null, body, apiDtnn.importDoc.businessMinutes.search, {
        headers: this.langHeaders(),
        context: new HttpContext().set(HttpApiService.REQUEST_ID, 'SEARCH_DOCUMENTS_DYNAMIC_INOUT'),
      })
      .pipe(
        catchError((err) => {
          console.warn('[DocumentDynamicService] Lỗi searchDocuments:', err);
          return of({
            content: [],
            pageNumber: 0,
            pageSize: params.pageSize,
            totalElements: 0,
            totalPages: 0,
          });
        }),
      );
  }

  /**
   * Số bản ghi theo trạng thái duyệt (`ALL` · `DuThao` · `ChoDuyet` · `DaDuyet` · `TuChoi`) với cùng điều kiện lọc của
   * danh sách, trừ ô trạng thái — số đếm trên tab trạng thái. Lỗi ⇒ `null` để tab ẩn số thay vì hiện 0 sai.
   */
  countByStatus(params: DocHeaderSearchParams): Observable<Record<string, number> | null> {
    const body = this.buildListQuery(params);
    return this.http
      .post<Record<string, number>, typeof body>(null, body, apiDtnn.importDoc.businessMinutes.countByStatus, {
        headers: this.langHeaders(),
        context: new HttpContext().set(HttpApiService.REQUEST_ID, 'COUNT_DOCUMENTS_BY_STATUS'),
      })
      .pipe(catchError(() => of(null)));
  }

  /**
   * Đích liên kết (DOC_CROSS_REF) của các dòng danh sách theo các vai — cho cột có CLICK_ACTION = REF_DOC.
   * Lỗi ⇒ trả rỗng: ô hiện chữ thường thay vì làm hỏng cả danh sách.
   */
  getRefLinks(docHeaderIds: number[], linkTypes: string[]): Observable<DocRefLinkDto[]> {
    const body = { docHeaderIds, linkTypes };
    return this.http
      .post<DocRefLinkDto[], typeof body>(null, body, apiDtnn.importDoc.businessMinutes.refLinks, {
        headers: this.langHeaders(),
        context: new HttpContext().set(HttpApiService.REQUEST_ID, 'GET_DOC_REF_LINKS'),
      })
      .pipe(
        map((links) => links ?? []),
        catchError(() => of([] as DocRefLinkDto[])),
      );
  }

  /**
   * "Xuất danh sách": cùng điều kiện lọc và thứ tự với `searchDocuments`, BE dựng tệp .xlsx cho TOÀN BỘ
   * danh sách đang lọc (không phân trang; quá trần số dòng thì BE báo lọc thêm).
   */
  exportList(params: DocHeaderSearchParams): Observable<Blob> {
    const body = this.buildListQuery(params);
    return this.http.post<Blob, typeof body>(null, body, apiDtnn.importDoc.businessMinutes.export, {
      // Tiêu đề cột + trạng thái trong file theo ngôn ngữ GIAO DIỆN, không theo ngôn ngữ trình duyệt (PM-620)
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'EXPORT_DOCUMENTS_DYNAMIC_INOUT'),
      responseType: 'blob' as 'json',
    });
  }

  /** Điều kiện lọc + thứ tự của màn danh sách — `search` và `export` dùng chung để hai endpoint không lệch nhau. */
  private buildListQuery(params: DocHeaderSearchParams) {
    return {
      filter: {
        direction: (params.direction || 'IMPORT').toUpperCase(),
        ...(params.keyword ? { keyword: params.keyword.trim() } : {}),
        ...(params.docNo ? { docNo: params.docNo.trim() } : {}),
        ...(params.docTypeCode ? { docTypeCode: params.docTypeCode } : {}),
        ...(params.planYear ? { planYear: Number(params.planYear) } : {}),
        ...(params.approvalStatus ? { approvalStatus: params.approvalStatus } : {}),
        ...(params.method ? { method: params.method } : {}),
        ...(params.processKey ? { processKey: params.processKey } : {}),
        ...(params.inspectionKind ? { inspectionKind: params.inspectionKind } : {}),
        ...(params.goodsGroup ? { goodsGroup: params.goodsGroup } : {}),
        ...(params.inspectionPeriodNo ? { inspectionPeriodNo: params.inspectionPeriodNo } : {}),
        ...(params.inspectionDate ? { inspectionDate: params.inspectionDate } : {}),
        ...(params.excludeApprovalStatuses?.length ? { excludeApprovalStatuses: params.excludeApprovalStatuses } : {}),
        ...(params.fieldFilters?.length ? { fieldFilters: params.fieldFilters } : {}),
        ...(params.withLabels && params.docTypeCode ? { withLabels: true } : {}),
      },
      sorts: this.buildSorts(params.sortField, params.sortDirection),
    };
  }

  /**
   * Thứ tự sắp xếp gửi BE. Cột sắp xếp khác `docHeaderId` thì thêm `docHeaderId` làm khoá phụ cùng chiều:
   * nhiều bản ghi trùng giá trị (vd cùng giây tạo) mà không có khoá phụ thì thứ tự không ổn định, sang trang sau
   * có thể lặp hoặc sót dòng.
   */
  private buildSorts(sortField?: string, sortDirection?: string): { field: string; direction: string }[] {
    const field = sortField || 'docHeaderId';
    const direction = (sortDirection || 'DESC').toUpperCase();
    return field === 'docHeaderId'
      ? [{ field, direction }]
      : [
          { field, direction },
          { field: 'docHeaderId', direction },
        ];
  }

  /**
   * Xóa chứng từ (chỉ xóa được bản ghi Dự thảo)
   */
  deleteDocument(id: number): Observable<void> {
    const url = apiDtnn.importDoc.businessMinutes.delete.replace('{id}', id.toString());
    return this.http.delete<void>(null, url, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'DELETE_DOCUMENT_DYNAMIC_INOUT'),
    }).pipe(tap(() => this.savedNotifier.notify(null)));
  }

  /**
   * Gọi API gen form chứng từ từ CONFIG-ENGINE-SERVICE:
   * GET /config-engine/api/business-minutes/render?code={code}&id={id}&key={key}
   * - Nếu không có ID: trả về khung form trắng.
   * - Nếu có ID/Key: trả về khung form kèm giá trị bản ghi.
   * - Nếu config-engine-service lỗi hoặc chưa chạy: tự động fallback sang category-service.
   * - `context.method` / `context.direction` (Hình thức, IMPORT/EXPORT của luồng đang mở): BE áp luật `LABEL` ⇒ nhãn ô theo
   *   hình thức (vd Số QĐ kiểm kê / Số QĐ điều chuyển). Bản ghi đã có id thì BE lấy METHOD của bản ghi.
   */
  getFormRender(
    code: string,
    recordId?: string | number | null,
    key?: string | null,
    context?: { method?: string | null; direction?: string | null } | null,
  ): Observable<DocType> {
    let url = `${apiDtnn.importDoc.businessMinutes.render}?code=${encodeURIComponent(code)}`;
    if (recordId !== null && recordId !== undefined && recordId !== '') {
      url += `&id=${encodeURIComponent(recordId)}`;
    }
    if (key !== null && key !== undefined && key !== '') {
      url += `&key=${encodeURIComponent(key)}`;
    }
    const method = context?.method?.trim();
    if (method) {
      url += `&method=${encodeURIComponent(method)}`;
    }
    const direction = context?.direction?.trim().toUpperCase();
    if (direction === 'IMPORT' || direction === 'EXPORT') {
      url += `&direction=${direction}`;
    }

    return this.http
      .get<DocType>(null, url, {
        headers: this.langHeaders(),
        context: new HttpContext().set(HttpApiService.REQUEST_ID, 'GET_DOCUMENT_FORM_RENDER_INOUT'),
      })
      .pipe(
        catchError((err) => {
          console.warn(
            '[DocumentDynamicService] config-engine-service render chưa phản hồi, fallback sang category-service:',
            err,
          );
          // Fallback sang DocTypeService của category-service (forceRefresh = true để không dính cache sessionStorage cũ)
          return this.docTypeService.getDocTypeByCode(code, recordId, true);
        }),
      );
  }

  /**
   * Danh sách chọn của trường có nguồn SQL hoặc API (backend tự phân giải). `gridKey` để trống = trường vùng đầu form.
   * Các lần gọi trong cùng một nhịp được gom thành một `POST /field-options/batch` (mỗi lô tối đa 100 trường).
   * Lỗi (SQL cấu hình sai, mất kết nối…) trả `[]` để ô chọn rỗng thay vì làm hỏng cả form.
   * `params`: giá trị các ô cha (DEPENDS_ON) — backend gán vào `:<FIELD_KEY>` của câu SQL.
   */
  getRemoteFieldOptions(
    code: string,
    fieldKey: string,
    gridKey?: string | null,
    params?: Record<string, string> | null,
  ): Observable<FieldOption[]> {
    return new Observable<FieldOption[]>((subscriber) => {
      const pending: PendingFieldOptions = {
        code,
        item: { fieldKey, gridKey: gridKey || null, params: { ...params } },
        subscriber,
      };
      this.pendingFieldOptions.push(pending);
      this.scheduleFieldOptionsFlush();
      return () => {
        // Huỷ trước khi lô được gửi ⇒ bỏ khỏi hàng đợi
        const idx = this.pendingFieldOptions.indexOf(pending);
        if (idx >= 0) {
          this.pendingFieldOptions.splice(idx, 1);
        }
      };
    });
  }

  private scheduleFieldOptionsFlush(): void {
    if (this.fieldOptionsFlushScheduled) {
      return;
    }
    this.fieldOptionsFlushScheduled = true;
    queueMicrotask(() => {
      this.fieldOptionsFlushScheduled = false;
      this.flushFieldOptions();
    });
  }

  private flushFieldOptions(): void {
    const byCode = new Map<string, PendingFieldOptions[]>();
    for (const pending of this.pendingFieldOptions.splice(0)) {
      byCode.set(pending.code, [...(byCode.get(pending.code) ?? []), pending]);
    }
    for (const [code, list] of byCode) {
      for (let i = 0; i < list.length; i += FIELD_OPTIONS_BATCH_SIZE) {
        this.sendFieldOptionsBatch(code, list.slice(i, i + FIELD_OPTIONS_BATCH_SIZE));
      }
    }
  }

  private sendFieldOptionsBatch(code: string, batch: PendingFieldOptions[]): void {
    const body = { code, items: batch.map((p) => p.item) };
    this.http
      .post<FieldOptionsBatchResult[], typeof body>(null, body, apiDtnn.importDoc.businessMinutes.fieldOptionsBatch, {
        headers: this.langHeaders(),
        context: new HttpContext().set(HttpApiService.REQUEST_ID, 'GET_DOCUMENT_FIELD_OPTIONS_BATCH'),
      })
      .pipe(
        catchError((err) => {
          console.warn('[DocumentDynamicService] Không tải được danh sách chọn (SQL/API) của chứng từ', code, err);
          return of([] as FieldOptionsBatchResult[]);
        }),
      )
      .subscribe((results) => {
        batch.forEach((pending, i) => {
          const result = Array.isArray(results) ? results[i] : undefined;
          if (result?.error) {
            console.warn(
              '[DocumentDynamicService] Không tải được danh sách chọn (SQL/API) của trường',
              pending.item.fieldKey,
              result.error,
            );
          }
          pending.subscriber.next((result?.options ?? []).map(toFieldOption));
          pending.subscriber.complete();
        });
      });
  }

  /**
   * Dòng sinh sẵn của lưới có nguồn (`sourceKind = 'SQL'`): backend chạy câu SQL cấu hình của lưới, `params` là giá
   * trị các ô cha (`sourceParams`). Mỗi dòng là `FIELD_KEY -> giá trị`, chỉ gồm cột của lưới.
   * Lỗi để AppInterceptor hiện toast — nơi gọi giữ nguyên dòng cũ.
   */
  getGridRows(code: string, gridKey: string, params: Record<string, string>): Observable<Record<string, unknown>[]> {
    const body = { code, gridKey, params };
    return this.http
      .post<Record<string, unknown>[], typeof body>(null, body, apiDtnn.importDoc.businessMinutes.gridRows, {
        headers: this.langHeaders(),
        context: new HttpContext().set(HttpApiService.REQUEST_ID, 'GET_DOCUMENT_GRID_ROWS'),
      })
      .pipe(map((rows) => (Array.isArray(rows) ? rows : [])));
  }

  /**
   * Phiếu kiểm tra chất lượng chọn "Theo biên bản bàn giao hồ sơ số": toàn bộ chứng từ của biên bản (BBBGHSO Đã duyệt),
   * khoá cột đã đổi sang lưới HỒ SƠ KÈM THEO. Lỗi để AppInterceptor hiện toast — nơi gọi giữ nguyên bảng đang có.
   */
  getHandoverDossierRows(docNo: string): Observable<Record<string, unknown>[]> {
    const body = { docNo };
    return this.http
      .post<Record<string, unknown>[], typeof body>(null, body, apiDtnn.importDoc.businessMinutes.handoverDossierRows, {
        headers: this.langHeaders(),
        context: new HttpContext().set(HttpApiService.REQUEST_ID, 'GET_HANDOVER_DOSSIER_ROWS'),
      })
      .pipe(map((rows) => (Array.isArray(rows) ? rows : [])));
  }

  /**
   * Lấy dữ liệu ngoài để điền form (DOC_TYPE_LOOKUP): nhập/đổi `triggerField` ⇒ BE gọi điểm kết nối đã cấu hình rồi trả
   * `FIELD_KEY -> giá trị` theo ánh xạ. `values` = các ô khác trên form, dùng được trong đường dẫn `${input.X}`.
   * Lỗi để AppInterceptor hiện toast — nơi gọi chỉ cần không điền gì.
   */
  lookupExternalData(
    code: string,
    triggerField: string,
    value: string,
    values: Record<string, string>,
  ): Observable<DocLookupResult> {
    const body = { code, triggerField, value, values };
    return this.http.post<DocLookupResult, typeof body>(null, body, apiDtnn.importDoc.businessMinutes.lookup, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'LOOKUP_DOCUMENT_EXTERNAL_DATA'),
    });
  }

  /** Nội dung tệp đã tải lên (theo khoá đối tượng) để xem ngay trên trình duyệt — PDF/ảnh hiện inline. */
  viewStoredFile(key: string): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.filesManagement.view, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'VIEW_DOCUMENT_GRID_FILE'),
      params: { key },
      responseType: 'blob' as 'json',
    });
  }

  /** Tải một tệp lên kho lưu trữ (MinIO) cho cột FILE của lưới; `key` là đường dẫn đối tượng để tải về sau. */
  uploadFile(file: File): Observable<UploadedFile> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<UploadedFile, FormData>(null, formData, apiDtnn.importDoc.businessMinutes.uploadFile, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'UPLOAD_DOCUMENT_GRID_FILE'),
    });
  }

  /**
   * Nội dung một tệp đã tải lên bằng {@link uploadFile} (cột FILE của lưới) theo `key` — để xem trong popup. Không truyền `bucket`
   * như lúc tải lên, để BE dùng cùng kho mặc định.
   */
  viewUploadedFile(key: string): Observable<Blob> {
    const params = new URLSearchParams({ key });
    return this.http.get<Blob>(null, `${apiDtnn.filesManagement.view}?${params}`, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'VIEW_DOCUMENT_GRID_FILE'),
      responseType: 'blob' as 'json',
    });
  }

  /**
   * Cây bước của quy trình đã deploy (bpm-service qua proxy category-service).
   * 404 (chưa deploy BPMN cho key này) hay lỗi mạng đều trả `null` — màn tự rơi về danh sách mọi biểu mẫu.
   */
  getFlowDefinition(processKey: string): Observable<WfDefinition | null> {
    return this.http
      .get<WfDefinition>(null, apiDtnn.bpm.flowDefinition, {
        headers: this.langHeaders(),
        context: new HttpContext().set(HttpApiService.REQUEST_ID, 'GET_FLOW_DEFINITION_DYNAMIC'),
        flowId: processKey,
      })
      .pipe(catchError(() => of(null)));
  }

  /**
   * Lấy danh sách cây biểu mẫu hệ thống (vẫn lấy từ DocTypeService danh mục)
   */
  getTreeDocTypes(forceRefresh = false): Observable<DocType[]> {
    return this.docTypeService.getTreeDocTypes(forceRefresh);
  }

  /**
   * Lấy chi tiết biên bản theo ID, có thể kèm văn bản PDF (base64) để xem trong popup.
   * includeDocument=true: trả thêm field document = { fileName, contentType, base64Content } (luôn PDF)
   * Lỗi sinh văn bản vẫn trả chi tiết, lý do lỗi ở documentError
   */
  getMinutesById(id: number, includeDocument = false): Observable<DocHeaderDto> {
    const url = apiDtnn.importDoc.businessMinutes.byId.replace('{id}', id.toString());
    return this.http.get<DocHeaderDto>(null, url, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'GET_BUSINESS_MINUTES_BY_ID'),
      params: { includeDocument: String(includeDocument) },
    });
  }

  /** Tạo chứng từ (luôn Dự thảo). `attrs` mang mọi trường đầu form; khoá STORAGE=HEADER được BE ghi sang DOC_HEADER. */
  createMinutes(dto: DocHeaderDto): Observable<DocHeaderDto> {
    return this.http.post<DocHeaderDto, DocHeaderDto>(null, dto, apiDtnn.importDoc.businessMinutes.create, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'CREATE_BUSINESS_MINUTES'),
    }).pipe(tap((saved) => this.savedNotifier.notify(saved?.docTypeCode)));
  }

  reserveQualityNumber(docTypeCode: string, direction: string): Observable<{ docNo: string; ticket: string }> {
    return this.http.post<{ docNo: string; ticket: string }, { docTypeCode: string; direction: string }>(
      null, { docTypeCode, direction }, apiDtnn.importDoc.businessMinutes.reserveNumber, { headers: this.langHeaders() });
  }

  /** Cập nhật chứng từ Dự thảo/Từ chối — BE ghi đè các cột header nên phải gửi đủ giá trị hiện có. */
  updateMinutes(dto: DocHeaderDto): Observable<DocHeaderDto> {
    return this.http.put<DocHeaderDto, DocHeaderDto>(null, dto, apiDtnn.importDoc.businessMinutes.update, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'UPDATE_BUSINESS_MINUTES'),
    }).pipe(tap((saved) => this.savedNotifier.notify(saved?.docTypeCode)));
  }

  getPreviewContent(id: number): Observable<DocPreviewContent> {
    return this.http.get<DocPreviewContent>(null, apiDtnn.importDoc.businessMinutes.previewContent.replace('{id}', String(id)),
      { headers: this.langHeaders() });
  }

  savePreviewContent(id: number, request: DocPreviewContentRequest): Observable<DocPreviewContent> {
    return this.http.put<DocPreviewContent, DocPreviewContentRequest>(null, request,
      apiDtnn.importDoc.businessMinutes.previewContent.replace('{id}', String(id)), { headers: this.langHeaders() });
  }

  /** Tạo/sửa rồi gửi duyệt trong cùng transaction: gửi duyệt bị chặn thì phần lưu cũng không ghi. */
  saveAndSubmit(minutes: DocHeaderDto, submit: DocSubmitRequest): Observable<DocHeaderDto> {
    const body = { minutes, submit };
    return this.http.post<DocHeaderDto, typeof body>(null, body, apiDtnn.importDoc.businessMinutes.saveAndSubmit, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'SAVE_AND_SUBMIT_BUSINESS_MINUTES'),
    }).pipe(tap((saved) => this.savedNotifier.notify(saved?.docTypeCode)));
  }

  /** Gửi duyệt chứng từ đã lưu (Dự thảo/Từ chối) ngay trên danh sách; màn chi tiết dùng `saveAndSubmit` vì còn phải lưu. */
  submit(id: number, request: DocSubmitRequest): Observable<DocHeaderDto> {
    return this.http
      .put<DocHeaderDto, DocSubmitRequest>(null, request, apiDtnn.importDoc.businessMinutes.submit, {
        headers: this.langHeaders(),
        context: new HttpContext()
          .set(HttpApiService.REQUEST_ID, 'SUBMIT_BUSINESS_MINUTES')
          .set(SKIP_ERROR_TOAST, true),
        id,
      })
      .pipe(
        tap((saved) => this.savedNotifier.notify(saved?.docTypeCode)),
        catchError((err) => this.reportBackendError(err)),
      );
  }

  /** Phê duyệt bằng máy chủ ký (REMOTE) — mã PIN ký số bắt buộc ở mỗi cấp, BE không lưu. */
  approve(id: number, pin: string): Observable<DocHeaderDto> {
    return this.http
      .put<DocHeaderDto, { pin: string; signMethod: 'REMOTE' }>(
        null,
        { pin, signMethod: 'REMOTE' },
        apiDtnn.importDoc.businessMinutes.approve,
        {
          headers: this.langHeaders(),
          context: new HttpContext()
            .set(HttpApiService.REQUEST_ID, 'APPROVE_BUSINESS_MINUTES')
            .set(SKIP_ERROR_TOAST, true),
          id,
        },
      )
      .pipe(
        tap((saved) => this.savedNotifier.notify(saved?.docTypeCode)),
        catchError((err) => this.reportBackendError(err)),
      );
  }

  /** Hình thức ký/duyệt form được hiện cho chứng từ. Lỗi ⇒ toast + lỗi lan lên (người gọi dừng, không đoán). */
  getApprovalMethods(id: number): Observable<DocApprovalMethods> {
    return this.http
      .get<unknown>(null, apiDtnn.importDoc.businessMinutes.approvalMethods, {
        headers: this.langHeaders(),
        context: new HttpContext()
          .set(HttpApiService.REQUEST_ID, 'GET_BUSINESS_MINUTES_APPROVAL_METHODS')
          .set(SKIP_ERROR_TOAST, true),
        params: { id: String(id) },
      })
      .pipe(
        map(toApprovalMethods),
        catchError((err) => this.reportBackendError(err)),
      );
  }

  /** Toast `detail` của BE (vd APPROVAL_METHOD_NOT_ALLOWED / REQUIRED) rồi ném lại lỗi cho người gọi. */
  private reportBackendError(err: unknown): Observable<never> {
    this.injector.get(ToastService).error(backendErrorMessage(err));
    return throwError(() => err);
  }

  reject(id: number, reason: string): Observable<DocHeaderDto> {
    return this.http.put<DocHeaderDto, { reason: string }>(null, { reason }, apiDtnn.importDoc.businessMinutes.reject, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'REJECT_BUSINESS_MINUTES'),
      id,
    }).pipe(tap((saved) => this.savedNotifier.notify(saved?.docTypeCode)));
  }

  /** Hủy chứng từ Đã duyệt — lý do bắt buộc. */
  cancel(id: number, reason: string): Observable<DocHeaderDto> {
    return this.http.put<DocHeaderDto, { reason: string }>(null, { reason }, apiDtnn.importDoc.businessMinutes.cancel, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'CANCEL_BUSINESS_MINUTES'),
      id,
    }).pipe(tap((saved) => this.savedNotifier.notify(saved?.docTypeCode)));
  }

  /** Cây Quyết định (chuỗi cấp trên + nhánh Chi cục) cho chế độ Tiến trình. */
  getDecisionTree(id: number): Observable<DecisionTree> {
    const url = apiDtnn.importDoc.businessMinutes.decisionTree.replace('{id}', id.toString());
    return this.http.get<DecisionTree>(null, url, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'GET_DECISION_TREE'),
    });
  }

  /**
   * Kết thúc nhập hàng của nhánh (Quyết định giao nhiệm vụ) — chỉ khi Đang thực hiện. Nhánh nhập thiếu chỉ tiêu thì
   * `reason` (Lý do không nhập đủ) bắt buộc — BE chặn nếu rỗng.
   */
  finishExecution(id: number, reason?: string | null, branchUnitId?: number | null): Observable<DocHeaderDto> {
    const url = apiDtnn.importDoc.businessMinutes.finishExecution.replace('{id}', id.toString());
    // branchUnitId: `id` là QĐ sinh nhánh, Kết thúc riêng Chi cục chưa có QĐ Chi cục
    const body = { ...(reason ? { reason } : {}), ...(branchUnitId ? { branchUnitId } : {}) };
    return this.http.post<DocHeaderDto, object>(null, body, url, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'FINISH_DECISION_EXECUTION'),
    });
  }

  /** Mở lại hồ sơ xuất hàng đã Kết thúc của QĐ đầu nhánh `id` (BR8) — nhánh hết đóng băng, QĐ về Đang thực hiện. */
  reopenExecution(id: number): Observable<DocHeaderDto> {
    const url = apiDtnn.importDoc.businessMinutes.reopenExecution.replace('{id}', id.toString());
    return this.http.post<DocHeaderDto, object>(null, {}, url, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'REOPEN_DECISION_EXECUTION'),
    });
  }

  /** Bắt đầu thực hiện nhập hàng cho Chi cục `branchUnitId` trên Quyết định sinh nhánh `id` — trả cây sau khi ghi. */
  startBranchExecution(id: number, branchUnitId: number | null): Observable<DecisionTree> {
    const url = apiDtnn.importDoc.businessMinutes.startExecution.replace('{id}', id.toString());
    return this.http.post<DecisionTree, object>(null, { branchUnitId }, url, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'START_DECISION_BRANCH_EXECUTION'),
    });
  }

  /** Đối chiếu chỉ tiêu của nhánh trước khi Kết thúc nhập hàng — chỉ đọc. */
  checkFinishExecution(id: number, branchUnitId?: number | null): Observable<FinishCheck> {
    const base = apiDtnn.importDoc.businessMinutes.finishExecutionCheck.replace('{id}', id.toString());
    const url = branchUnitId ? `${base}?branchUnitId=${branchUnitId}` : base;
    return this.http.get<FinishCheck>(null, url, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'CHECK_FINISH_DECISION_EXECUTION'),
    });
  }

  /** Nhân bản thành bản Dự thảo mới (số hiệu cấp lại). */
  clone(id: number): Observable<DocHeaderDto> {
    return this.http.post<DocHeaderDto, object>(null, {}, apiDtnn.importDoc.businessMinutes.clone, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'CLONE_BUSINESS_MINUTES'),
      id,
    });
  }

  /** Tải văn bản phê duyệt ký ngoài; trả `documentId` để gửi kèm khi gửi duyệt bên ngoài. */
  uploadApprovalDocument(file: File): Observable<number> {
    const formData = new FormData();
    // Phần `document` là JSON nên phải là Blob có content-type — @RequestPart cần Content-Type để bind.
    formData.append(
      'document',
      new Blob([JSON.stringify({ documentName: file.name, status: 1 })], { type: 'application/json' }),
    );
    formData.append('files', file, file.name);
    return this.http
      .post<{ documentId: number }, FormData>(null, formData, apiDtnn.importDoc.businessMinutes.documentUpload, {
        headers: this.langHeaders(),
        context: new HttpContext().set(HttpApiService.REQUEST_ID, 'UPLOAD_EXTERNAL_APPROVAL_DOCUMENT'),
      })
      .pipe(map((res) => res.documentId));
  }

  /**
   * Tải văn bản sinh từ mẫu MinIO theo định dạng đã chọn (PDF/Word).
   * attachment=false (mặc định): inline preview
   * attachment=true: tải xuống (Content-Disposition: attachment)
   * Trả Blob để FE tạo URL.createObjectURL hoặc tải file
   */
  /**
   * `view` = true: BE luôn trả PDF (popup xem nhúng iframe, trình duyệt không nhúng được Word).
   * Mặc định theo `DOC_TYPE.OUTPUT_FORMAT` — dùng cho tải về.
   */
  renderDocument(id: number, attachment = false, view = false): Observable<Blob> {
    const url = apiDtnn.importDoc.businessMinutes.renderFile.replace('{id}', id.toString());
    return this.http.get<Blob>(null, url, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'RENDER_BUSINESS_MINUTES_DOCUMENT'),
      params: { attachment: String(attachment), view: String(view) },
      responseType: 'blob' as any,
    });
  }

  /** Tải xuống serial ĐÃ LƯU của phiếu Xuất hàng theo serial (4 cột: Số serial · Mã hàng hóa · Mã ngăn kho · Mã lô kho). */
  exportSerials(id: number): Observable<Blob> {
    const url = apiDtnn.importDoc.businessMinutes.serialExport.replace('{id}', id.toString());
    return this.http.get<Blob>(null, url, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'EXPORT_DOCUMENT_SERIALS'),
      responseType: 'blob' as any,
    });
  }

  /**
   * Đọc tệp Excel thành các dòng chữ của lưới (`FIELD_KEY → chữ`). Chỉ đọc: BE không ghi gì, dòng chỉ vào CSDL khi người
   * dùng bấm Lưu. Lỗi (lưới không cho nhập, tệp sai định dạng, không nhận ra cột…) để nguyên cho màn hiện message của BE.
   */
  importGridRows(code: string, gridKey: string, file: File): Observable<GridImportResult> {
    const formData = new FormData();
    formData.append('code', code);
    formData.append('gridKey', gridKey);
    formData.append('file', file, file.name);
    return this.http.post<GridImportResult, FormData>(null, formData, apiDtnn.importDoc.businessMinutes.gridImport, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'IMPORT_GRID_ROWS_FROM_EXCEL'),
    });
  }

  /** Serial còn trong kho thuộc vị trí và mặt hàng của phiếu. Lỗi mạng thì coi như chưa có serial, không chặn form. */
  getStockSerials(ctx: SerialContext): Observable<StockSerial[]> {
    return this.http
      .post<StockSerial[], SerialContext>(null, ctx, apiDtnn.importDoc.businessMinutes.stockSerials, {
        headers: this.langHeaders(),
        context: new HttpContext().set(HttpApiService.REQUEST_ID, 'GET_STOCK_SERIALS'),
      })
      .pipe(
        map((rows) => (Array.isArray(rows) ? rows : [])),
        catchError((err) => {
          console.warn('[DocumentDynamicService] Không lấy được danh sách serial', ctx.code, err);
          return of([] as StockSerial[]);
        }),
      );
  }

  /** Kiểm tra file serial: hợp lệ thì trả các dòng; sai thì lỗi của BE (mỗi dòng sai một lỗi trong `message`) để màn hiện. */
  importSerials(file: File, ctx: SerialContext): Observable<SerialImportResult> {
    const formData = new FormData();
    formData.append('code', ctx.code);
    formData.append('gridKey', ctx.gridKey);
    for (const key of ['warehouseId', 'goodsId', 'required', 'voucherNo', 'excludeDocHeaderId'] as const) {
      const value = ctx[key];
      if (value !== null && value !== undefined && value !== '') {
        formData.append(key, String(value));
      }
    }
    formData.append('file', file, file.name);
    return this.http.post<SerialImportResult, FormData>(null, formData, apiDtnn.importDoc.businessMinutes.serialImport, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'IMPORT_SERIALS_FROM_EXCEL'),
    });
  }

  /** File mẫu `mau-nhap-serial.xlsx` (1 dòng tiêu đề, 4 cột). */
  downloadSerialTemplate(): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.importDoc.businessMinutes.serialImportTemplate, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'DOWNLOAD_SERIAL_TEMPLATE'),
      responseType: 'blob' as any,
    });
  }

  /**
   * Xem trước văn bản (PDF) từ dữ liệu đang nhập trên form — chứng từ chưa lưu hoặc đang sửa chưa lưu.
   * Body giống lúc lưu; BE không ghi gì và không cấp số chứng từ.
   */
  renderPreviewFromForm(dto: DocHeaderDto): Observable<Blob> {
    return this.http.post<Blob, DocHeaderDto>(null, dto, apiDtnn.importDoc.businessMinutes.renderPreview, {
      headers: this.langHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'RENDER_PREVIEW_FROM_FORM'),
      responseType: 'blob' as any,
    });
  }
}
