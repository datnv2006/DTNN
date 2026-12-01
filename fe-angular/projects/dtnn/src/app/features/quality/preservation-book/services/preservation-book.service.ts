import { HttpClient, HttpContext, type HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import { Observable, catchError, forkJoin, map, of } from 'rxjs';
import type {
  SignerPlan,
  SignerPlanSource,
} from '../../../document-dynamic/components/signer-plan-dialog/signer-plan.dto';
import type { QualityPageResponse } from '../../shared/dto/quality-common.dto';
import {
  type ContractRow,
  PRESERVATION_BOOK_REQUEST_ID,
  PRESERVATION_CLUSTER_DOMAIN,
  type PreservationCategoryRef,
  toContractOptions,
} from '../constants/preservation-book.const';
import type {
  PreservationAccessoryOption,
  PreservationBook,
  PreservationBookRequest,
  PreservationBookSearchCriteria,
  PreservationBookSearchParams,
  PreservationBookSubmitRequest,
  PreservationContractOption,
  PreservationCriteriaOption,
  PreservationIncidentRequest,
  PreservationLog,
  PreservationStockInfo,
} from '../dto/preservation-book.dto';

export { PRESERVATION_BOOK_REQUEST_ID };

const normalizeText = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : undefined;
};

const normalizeBook = (row: PreservationBook): PreservationBook => ({ ...row, logs: row.logs ?? [] });

/** Bộ lọc gửi lên `/search` và `/export` — dựng một chỗ để hai endpoint không lệch điều kiện. */
const toFilter = (criteria: PreservationBookSearchCriteria): Record<string, unknown> => ({
  keyword: normalizeText(criteria.keyword),
  siteId: criteria.siteId ?? null,
  binName: normalizeText(criteria.binName),
  goodsCategoryIds: criteria.goodsCategoryIds ?? null,
  goodsName: normalizeText(criteria.goodsName),
  checkType: criteria.checkType ?? null,
  keeper: normalizeText(criteria.keeper),
  qtyKeyword: normalizeText(criteria.qtyKeyword),
  preservationMethod: normalizeText(criteria.preservationMethod),
  approvalStatus: criteria.approvalStatus ?? null,
  fromDate: criteria.fromDate ?? null,
  toDate: criteria.toDate ?? null,
});

/** Bỏ field chỉ đọc backend tự suy (tên kho, tên hàng, audit, lý do từ chối). */
const toPayload = (data: PreservationBookRequest): Record<string, unknown> => {
  const {
    branchName: _branchName,
    siteName: _siteName,
    buildingName: _buildingName,
    binName: _binName,
    compartmentName: _compartmentName,
    lotName: _lotName,
    siteId: _siteId,
    buildingId: _buildingId,
    compartmentId: _compartmentId,
    lotId: _lotId,
    goodsName: _goodsName,
    inspector: _inspector,
    inspectorUserId: _inspectorUserId,
    logStatus: _logStatus,
    reopenBlocked: _reopenBlocked,
    openedDate: _openedDate,
    closedAt: _closedAt,
    reopenedAt: _reopenedAt,
    logCount: _logCount,
    goodsCategoryName: _goodsCategoryName,
    manufactureYear: _manufactureYear,
    origin: _origin,
    cropSeason: _cropSeason,
    rejectReason: _rejectReason,
    createdBy: _createdBy,
    createdAt: _createdAt,
    updatedBy: _updatedBy,
    updatedAt: _updatedAt,
    logs: _logs,
    ...rest
  } = data;
  return {
    ...rest,
    decisionNo: normalizeText(rest.decisionNo) ?? null,
    contractNo: normalizeText(rest.contractNo) ?? null,
    bookNo: normalizeText(rest.bookNo) ?? null,
    keeper: normalizeText(rest.keeper) ?? null,
    uom: normalizeText(rest.uom) ?? null,
    preservationMethod: normalizeText(rest.preservationMethod) ?? null,
    note: normalizeText(rest.note) ?? null,
  };
};

/** Bỏ cờ chỉ có ở client (`dirty`) và chuẩn hóa chuỗi trước khi gửi một lần ghi chép. */
const toLogPayload = (row: PreservationLog): Record<string, unknown> => ({
  id: row.id ?? null,
  logDate: row.logDate ?? null,
  checkType: row.checkType ?? null,
  performer: normalizeText(row.performer) ?? null,
  performerPosition: normalizeText(row.performerPosition) ?? null,
  content: normalizeText(row.content) ?? null,
  note: normalizeText(row.note) ?? null,
  hasIncident: !!row.hasIncident,
  // Đặc tả 12/10: lưu = đã ký — PIN đi kèm, backend ký cùng giao dịch và không lưu PIN.
  pin: row.pin ?? null,
  items: (row.items ?? []).map((item, index) => ({
    criteriaId: item.criteriaId ?? null,
    seqNo: item.seqNo ?? index + 1,
    indicatorType: item.indicatorType ?? null,
    criteriaName: item.criteriaName ?? null,
    measureUnit: item.measureUnit ?? null,
    requirement: item.requirement ?? null,
    measuredValue: normalizeText(item.measuredValue) ?? null,
    iotValue: item.iotValue ?? null,
    iotAt: item.iotAt ?? null,
    isPass: item.isPass ?? null,
    failReason: normalizeText(item.failReason) ?? null,
  })),
});

/** API Sổ theo dõi bảo quản (`/inventory/api/preservation-book/*`). */
@Injectable()
export class PreservationBookService {
  private readonly http = inject(AppHttpApiService);
  private readonly httpClient = inject(HttpClient);

  private ctx(requestId: string) {
    return { context: new HttpContext().set(HttpApiService.REQUEST_ID, requestId) };
  }

  /**
   * Như {@link ctx} nhưng TẮT toast lỗi toàn cục: lỗi backend khi lưu bìa sổ (vd đã có sổ hiệu lực cho lô + mặt hàng) hiện
   * trong dải thông báo đầu form (md "Validate"), không bung thêm toast thứ hai.
   */
  private silentCtx(requestId: string) {
    return { context: new HttpContext().set(HttpApiService.REQUEST_ID, requestId).set(SKIP_ERROR_TOAST, true) };
  }

  search(params: PreservationBookSearchParams): Observable<QualityPageResponse<PreservationBook>> {
    const body = {
      filter: toFilter(params),
      pagination: { page: params.page, size: params.pageSize },
      // Chỉ gửi cột người dùng chọn. KHÔNG gửi kèm sort phá hòa: khóa chính mỗi bảng một tên
      // (`criteriaSetId`, `bookId`, `docHeaderId`…) nên FE đoán sẽ ném
      // "No property 'id' found for type ..." — backend tự nối khóa của nó.
      sorts: [{ field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() }],
    };
    return this.http
      .post<QualityPageResponse<PreservationBook>, typeof body>(
        null,
        body,
        apiDtnn.preservationBook.search,
        this.ctx(PRESERVATION_BOOK_REQUEST_ID.SEARCH),
      )
      .pipe(
        map((res) => ({
          content: (res?.content ?? []).map(normalizeBook),
          totalElements: res?.totalElements ?? 0,
          totalPages: res?.totalPages ?? 0,
          pageSize: res?.pageSize ?? params.pageSize,
        })),
      );
  }

  getById(id: number): Observable<PreservationBook> {
    return this.http
      .get<PreservationBook>(null, apiDtnn.preservationBook.byId, {
        ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.BY_ID),
        id,
      })
      .pipe(map(normalizeBook));
  }

  create(data: PreservationBookRequest): Observable<PreservationBook> {
    return this.http
      .post<PreservationBook, Record<string, unknown>>(
        null,
        toPayload(data),
        apiDtnn.preservationBook.create,
        this.silentCtx(PRESERVATION_BOOK_REQUEST_ID.CREATE),
      )
      .pipe(map(normalizeBook));
  }

  update(data: PreservationBookRequest): Observable<PreservationBook> {
    return this.http
      .put<PreservationBook, Record<string, unknown>>(
        null,
        toPayload(data),
        apiDtnn.preservationBook.update,
        this.silentCtx(PRESERVATION_BOOK_REQUEST_ID.UPDATE),
      )
      .pipe(map(normalizeBook));
  }

  save(data: PreservationBookRequest): Observable<PreservationBook> {
    return data.id ? this.update(data) : this.create(data);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.preservationBook.delete, {
      ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.DELETE),
      id,
    });
  }

  logs(bookId: number): Observable<PreservationLog[]> {
    return this.http
      .get<PreservationLog[]>(null, apiDtnn.preservationBook.logs, {
        ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.LOGS),
        id: bookId,
      })
      .pipe(map((rows) => rows ?? []));
  }

  addLog(bookId: number, row: PreservationLog): Observable<PreservationLog> {
    return this.http.post<PreservationLog, Record<string, unknown>>(
      null,
      toLogPayload(row),
      apiDtnn.preservationBook.logs,
      { ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.ADD_LOG), id: bookId },
    );
  }

  /**
   * "Ký số ngay" một dòng nhật ký đã lưu. Mã PIN chỉ bắt buộc nhập (chưa có dịch vụ ký số thật),
   * backend không lưu PIN — chỉ ghi người ký + thời điểm vào `DOC_SIGNATURE`.
   */
  signLog(bookId: number, logId: number, pin: string): Observable<PreservationLog> {
    const body = { pin };
    return this.http.put<PreservationLog, typeof body>(null, body, apiDtnn.preservationBook.signLog, {
      ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.SIGN_LOG),
      id: bookId,
      logId,
    });
  }

  /**
   * "Hủy bản ghi" một ghi chép đã ký (đặc tả 12/10) — bắt buộc lý do ≤ 1000 ký tự; dòng chuyển Đã hủy.
   */
  cancelLog(bookId: number, logId: number, reason: string): Observable<PreservationLog> {
    const body = { reason };
    return this.http.put<PreservationLog, typeof body>(null, body, apiDtnn.preservationBook.cancelLog, {
      ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.CANCEL_LOG),
      id: bookId,
      logId,
    });
  }

  /** Popup "Nhập kết quả xử lý sự cố" (đặc tả 21/10) — dòng chuyển Đã xử lý; nhập lại được (ghi đè). */
  saveIncident(bookId: number, logId: number, body: PreservationIncidentRequest): Observable<PreservationLog> {
    return this.http.put<PreservationLog, PreservationIncidentRequest>(null, body, apiDtnn.preservationBook.incidentLog, {
      ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.SAVE_INCIDENT),
      id: bookId,
      logId,
    });
  }

  /**
   * Phụ kiện chọn được cho ô "Phụ kiện" của popup Nhập kết quả xử lý sự cố — CHỈ Sổ Vật tư - thiết bị (So-bao-quan.md 28/10,
   * dòng 206): lấy từ "Danh sách bộ phận/phụ kiện", tab Phụ kiện, chỉ phụ kiện còn Hiệu lực, hiển thị "Tên (Mã)" sắp theo Mã,
   * lọc theo hàng hóa của sổ.
   *
   * ⚠ Danh mục đó (`docs/danh-muc/Danh_muc_bo_phan_phu_kien/`) CHƯA có trong BE / FE / DB và không có trên plan nên hiện luôn
   * trả RỖNG: ô Phụ kiện không có lựa chọn và hiện chú thích "Hàng hóa này chưa có phụ kiện …". Khi danh mục có API thì nối
   * VÀO ĐÂY — popup và facade không phải sửa.
   */
  accessoryOptions(_book: Pick<PreservationBook, 'goodsId' | 'goodsCategoryId'>): Observable<PreservationAccessoryOption[]> {
    return of([]);
  }

  /**
   * Upload 1 file đính kèm kết quả xử lý sự cố → `documentId` (gắn vào dòng nhật ký khi Lưu kết quả). Đi thẳng
   * `HttpClient` vì multipart — xem {@link uploadApprovalDocument}.
   */
  uploadIncidentFile(file: File): Observable<number> {
    const formData = new FormData();
    formData.append(
      'document',
      new Blob([JSON.stringify({ documentName: file.name, documentType: 'PRESERVATION_INCIDENT', status: 1 })], {
        type: 'application/json',
      }),
    );
    formData.append('files', file, file.name);
    return this.httpClient
      .post<{ data?: { documentId?: number } }>(apiDtnn.preservationBook.documentUpload, formData, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_BOOK_REQUEST_ID.UPLOAD_INCIDENT_FILE),
      })
      .pipe(
        map((res) => {
          const documentId = (res?.data ?? (res as { documentId?: number }))?.documentId;
          if (documentId == null) {
            throw new Error('Upload file kết quả xử lý sự cố không trả về documentId.');
          }
          return documentId;
        }),
      );
  }

  /**
   * Ô "Số hợp đồng": hợp đồng + từng dòng hàng (BA 14/10, câu 16). Lỗi thì trả rỗng — ô vẫn hiện,
   * interceptor đã báo lỗi.
   */
  contracts(): Observable<PreservationContractOption[]> {
    return this.http
      .get<ContractRow[]>(null, apiDtnn.preservationBook.contracts, this.ctx(PRESERVATION_BOOK_REQUEST_ID.CONTRACTS))
      .pipe(
        map((rows) => toContractOptions(rows ?? [])),
        catchError(() => of([])),
      );
  }

  /**
   * Loại hàng (kèm MÃ) + bảng gán cụm `PRESERVATION_CLUSTER` cho thanh chọn cụm. Bảng gán lỗi/chưa khai
   * thì trả map rỗng — cụm rơi về xếp theo tên.
   */
  clusterSource(): Observable<{ categories: PreservationCategoryRef[]; assignments: Map<string, string> }> {
    const body = {
      filter: { status: 1 },
      pagination: { page: 1, size: 500 },
      sorts: [{ field: 'categoryCode', direction: 'ASC' }],
    };
    const categories$ = this.http
      .post<
        QualityPageResponse<{ id?: number | null; categoryCode?: string | null; categoryName?: string | null }>,
        typeof body
      >(null, body, apiDtnn.goodsCategory.search, this.ctx(PRESERVATION_BOOK_REQUEST_ID.CLUSTERS))
      .pipe(
        map((page) =>
          (page?.content ?? [])
            .filter((row) => row.id != null)
            .map((row) => ({ id: row.id as number, code: row.categoryCode ?? null, name: row.categoryName ?? null })),
        ),
      );
    const assignments$ = this.http
      .get<{ code?: string | null; value?: string | null }[]>(null, apiDtnn.apDomain.byTypeActive, {
        ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.CLUSTERS),
        type: PRESERVATION_CLUSTER_DOMAIN,
      })
      .pipe(
        map(
          (rows) =>
            new Map(
              (rows ?? [])
                .filter((row) => (row.code ?? '').trim() && (row.value ?? '').trim())
                .map((row) => [(row.code as string).trim().toUpperCase(), (row.value as string).trim().toUpperCase()]),
            ),
        ),
        catchError(() => of(new Map<string, string>())),
      );
    return forkJoin({ categories: categories$, assignments: assignments$ });
  }

  /**
   * Chỉ tiêu nạp vào Mục 2 modal "Ghi chép bảo quản". Query string GHÉP TAY — xem ghi chú ở
   * {@link stockInfo}.
   */
  criteria(
    goodsCategoryId: number | null | undefined,
    goodsId: number | null | undefined,
    checkType: string,
  ): Observable<PreservationCriteriaOption[]> {
    const query = [
      goodsCategoryId != null ? `goodsCategoryId=${goodsCategoryId}` : '',
      goodsId != null ? `goodsId=${goodsId}` : '',
      `checkType=${encodeURIComponent(checkType)}`,
    ]
      .filter(Boolean)
      .join('&');
    return this.http
      .get<PreservationCriteriaOption[]>(
        null,
        `${apiDtnn.preservationBook.criteria}?${query}`,
        this.ctx(PRESERVATION_BOOK_REQUEST_ID.CRITERIA),
      )
      .pipe(map((rows) => rows ?? []));
  }

  // ----- Trạng thái sổ --------------------------------------------------------------------------

  closeBook(id: number): Observable<PreservationBook> {
    return this.http
      .put<PreservationBook, Record<string, never>>(null, {}, apiDtnn.preservationBook.close, {
        ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.CLOSE),
        id,
      })
      .pipe(map(normalizeBook));
  }

  reopenBook(id: number): Observable<PreservationBook> {
    return this.http
      .put<PreservationBook, Record<string, never>>(null, {}, apiDtnn.preservationBook.reopen, {
        ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.REOPEN),
        id,
      })
      .pipe(map(normalizeBook));
  }

  // ----- Luồng duyệt ----------------------------------------------------------------------------

  /**
   * Gửi duyệt; nhánh EXTERNAL (đủ số + ngày văn bản + file scan) backend cho sang thẳng Đã duyệt.
   * `documentIds` BẮT BUỘC khi EXTERNAL — id trả về từ {@link uploadApprovalDocument}.
   */
  submit(id: number, data?: PreservationBookSubmitRequest, documentIds?: number[]): Observable<PreservationBook> {
    const body = {
      signSubmitMode: data?.signSubmitMode ?? 'INTERNAL',
      extApprovalNo: normalizeText(data?.extApprovalNo) ?? null,
      extApprovalDate: data?.extApprovalDate ?? null,
      documentIds: documentIds ?? null,
    };
    return this.http
      .put<PreservationBook, typeof body>(null, body, apiDtnn.preservationBook.submit, {
        ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.SUBMIT),
        id,
      })
      .pipe(map(normalizeBook));
  }

  /**
   * Upload văn bản phê duyệt bên ngoài — trả `documentId` để gắn vào {@link submit}.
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
      .post<{ data?: { documentId?: number } }>(apiDtnn.preservationBook.documentUpload, formData, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, PRESERVATION_BOOK_REQUEST_ID.UPLOAD_DOCUMENT),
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

  /** Nguồn dữ liệu popup chọn người ký (4 bước) — cùng khuôn `DocSignerController` của nhập/xuất. */
  readonly signerSource: SignerPlanSource = {
    plan: (id) =>
      this.http.get<SignerPlan>(null, apiDtnn.preservationBook.signerPlan, {
        ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.SIGNER_PLAN),
        id,
      }),
    save: (id, signers) =>
      this.http.put<SignerPlan, Record<string, string>>(null, signers, apiDtnn.preservationBook.signers, {
        ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.SAVE_SIGNERS),
        id,
      }),
  };

  /** Phê duyệt = ký số bước đang giao cho mình; PIN chỉ kiểm không rỗng, backend không lưu. */
  approve(id: number, pin: string): Observable<PreservationBook> {
    const body = { pin };
    return this.http
      .put<PreservationBook, typeof body>(null, body, apiDtnn.preservationBook.approve, {
        ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.APPROVE),
        id,
      })
      .pipe(map(normalizeBook));
  }

  /** Văn bản M05-HD dạng PDF để xem (inline) — backend chọn bản ký cuối / file scan / sinh từ mẫu. */
  render(id: number): Observable<Blob> {
    return this.http.get<Blob>(null, `${apiDtnn.preservationBook.render}?attachment=false`, {
      ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.RENDER),
      id,
      responseType: 'blob' as 'json',
    });
  }

  /** "Xem văn bản" ở Thêm mới / Chỉnh sửa (So-bao-quan.md dòng 129): PDF từ dữ liệu form — không validate, không lưu. */
  preview(data: PreservationBookRequest): Observable<Blob> {
    return this.http.post<Blob, PreservationBookRequest>(null, data, apiDtnn.preservationBook.preview, {
      ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.RENDER),
      responseType: 'blob' as 'json',
    });
  }

  /** Như {@link render} nhưng `attachment=true` và trả cả response để đọc tên file ở `Content-Disposition`. */
  download(id: number): Observable<HttpResponse<Blob>> {
    return this.http.get<HttpResponse<Blob>>(null, `${apiDtnn.preservationBook.render}?attachment=true`, {
      ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.RENDER),
      id,
      responseType: 'blob',
      observe: 'response',
    });
  }

  reject(id: number, reason: string): Observable<PreservationBook> {
    const body = { reason: reason.trim() };
    return this.http
      .put<PreservationBook, typeof body>(null, body, apiDtnn.preservationBook.reject, {
        ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.REJECT),
        id,
      })
      .pipe(map(normalizeBook));
  }

  /**
   * Dữ liệu tự điền trang bìa theo nút kho Lô/Ngăn.
   *
   * Query string GHÉP TAY: `HttpApiService` chỉ thay các `{placeholder}` trong URL, khóa lạ trong
   * options KHÔNG thành query param (đã mất một buổi vì bẫy này ở màn bảo hành VTTB).
   */
  stockInfo(warehouseId: number): Observable<PreservationStockInfo> {
    const url = `${apiDtnn.preservationBook.stockInfo}?warehouseId=${warehouseId}`;
    return this.http
      .get<PreservationStockInfo>(null, url, this.ctx(PRESERVATION_BOOK_REQUEST_ID.STOCK_INFO))
      .pipe(map((info) => info ?? {}));
  }

  /** "Xuất danh sách" — cùng bộ lọc với `/search`, backend dựng file, không phân trang. */
  exportList(criteria: PreservationBookSearchCriteria): Observable<Blob> {
    const body = { filter: toFilter(criteria) };
    return this.http.post<Blob, typeof body>(null, body, apiDtnn.preservationBook.export, {
      ...this.ctx(PRESERVATION_BOOK_REQUEST_ID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }
}
