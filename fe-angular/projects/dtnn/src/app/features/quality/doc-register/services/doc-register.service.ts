import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { SKIP_GLOBAL_LOADING } from '@core/global-loading.interceptor';
import { AppHttpApiService } from '@core/http-api.service';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import { type Observable, catchError, map, of, switchMap, throwError } from 'rxjs';
import type { QualityPageResponse } from '../../shared/dto/quality-common.dto';
import {
  DOC_REGISTER_DOCUMENT_TYPE,
  DOC_REGISTER_MAX_LENGTH,
  DOC_REGISTER_REQUEST_ID,
} from '../constants/doc-register.const';
import type {
  DocRegisterImportResult,
  DocRegisterOptions,
  DocRegisterRecord,
  DocRegisterRequest,
  DocRegisterSearchCriteria,
  DocRegisterSearchParams,
  DocRegisterTree,
  DocRegisterUploadedDocument,
} from '../dto/doc-register.dto';

/** Tách khỏi `HttpContext` để từng lời gọi chọn: bỏ overlay chặn trang, hoặc bỏ cả toast lỗi (việc chạy ngầm). */
interface RequestFlags {
  skipLoading?: boolean;
  skipErrorToast?: boolean;
}

/** Bản ghi thô của `POST /documents/upload` (`DocumentRes`) — chỉ phần màn này đọc. */
interface UploadedDocumentRow {
  documentId?: number | null;
  documentName?: string | null;
  files?: { fileId?: number | null; fileName?: string | null; fileSize?: number | null }[] | null;
}

/**
 * Upload trả 200 nhưng tài liệu không dùng được: thiếu `documentId`, hoặc backend không lưu được tệp (tệp rỗng, kho lưu
 * lỗi). Khác lỗi HTTP — interceptor không báo gì — nên nơi gọi tự báo cho người dùng.
 */
export class DocRegisterUploadError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'DocRegisterUploadError';
  }
}

/** Cắt 2 đầu + gộp khoảng trắng giữa; rỗng thì `undefined` để không gửi điều kiện lọc trống. */
const normalizeText = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : undefined;
};

/**
 * Bộ lọc gửi lên `/search` và `/export` — dựng MỘT chỗ để hai endpoint không lệch điều kiện.
 *
 * Chỉ ô tìm nhanh (chữ người dùng gõ) mới chuẩn hóa khoảng trắng. Số hợp đồng / Tổ chức giám định / Gói thầu là giá
 * trị CHỌN từ danh sách rồi so khớp đúng nguyên văn ở backend nên gửi nguyên, không gộp khoảng trắng.
 */
const toFilter = (criteria: DocRegisterSearchCriteria): Record<string, unknown> => ({
  keyword: normalizeText(criteria.keyword) ?? null,
  warehouseId: criteria.warehouseId ?? null,
  supplierId: criteria.supplierId ?? null,
  inspectionOrg: criteria.inspectionOrg || null,
  goodsCategoryId: criteria.goodsCategoryId ?? null,
  goodsId: criteria.goodsId ?? null,
  contractNo: criteria.contractNo || null,
  bidPackage: criteria.bidPackage || null,
  docDateFrom: criteria.docDateFrom ?? null,
  docDateTo: criteria.docDateTo ?? null,
  treeGoodsCategoryId: criteria.treeGoodsCategoryId ?? null,
  treeGoodsId: criteria.treeGoodsId ?? null,
});

/**
 * API màn Quản lý chứng thư (`/inventory/api/doc-register/*`) và upload/xóa tài liệu đính kèm
 * (`/inventory/api/documents/*`).
 *
 * `providedIn: 'root'` — popup mở qua PrimeNG `DialogService` nhận injector GỐC nên không `inject()` được service khai ở
 * `providers` của route; service này không giữ state nên dùng chung một instance không có hại.
 */
@Injectable({ providedIn: 'root' })
export class DocRegisterService {
  private readonly http = inject(AppHttpApiService);

  private ctx(requestId: string, flags: RequestFlags = {}) {
    let context = new HttpContext().set(HttpApiService.REQUEST_ID, requestId);
    if (flags.skipLoading) {
      context = context.set(SKIP_GLOBAL_LOADING, true);
    }
    if (flags.skipErrorToast) {
      context = context.set(SKIP_ERROR_TOAST, true);
    }
    return { context };
  }

  /**
   * Tìm kiếm có phân trang. `POST` nên mặc định bị overlay chặn cả trang; tìm kiếm chỉ ĐỌC và ô tìm nhanh gọi lại sau
   * mỗi lần ngừng gõ, nên bỏ overlay (bảng đã có chỉ báo `loading` riêng).
   */
  search(params: DocRegisterSearchParams): Observable<QualityPageResponse<DocRegisterRecord>> {
    const body = {
      filter: toFilter(params),
      // `params.page` 1-based — đúng quy ước backend (`pagination.page` đếm từ 1).
      pagination: { page: params.page, size: params.pageSize },
      // Chỉ cột người dùng chọn / mặc định mới nhất lên đầu; backend tự nối khóa chính để phá hòa.
      sorts: [{ field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() }],
    };
    return this.http
      .post<QualityPageResponse<DocRegisterRecord>, typeof body>(
        null,
        body,
        apiDtnn.docRegister.search,
        this.ctx(DOC_REGISTER_REQUEST_ID.SEARCH, { skipLoading: true }),
      )
      .pipe(
        map((res) => ({
          content: res?.content ?? [],
          totalElements: res?.totalElements ?? 0,
          totalPages: res?.totalPages ?? 0,
          pageSize: res?.pageSize ?? params.pageSize,
        })),
      );
  }

  /** Chi tiết một chứng thư, kèm danh sách tệp đính kèm. */
  getById(id: number): Observable<DocRegisterRecord> {
    return this.http.get<DocRegisterRecord>(null, apiDtnn.docRegister.byId, {
      ...this.ctx(DOC_REGISTER_REQUEST_ID.BY_ID),
      id,
    });
  }

  create(request: DocRegisterRequest): Observable<DocRegisterRecord> {
    return this.http.post<DocRegisterRecord, DocRegisterRequest>(
      null,
      request,
      apiDtnn.docRegister.create,
      this.ctx(DOC_REGISTER_REQUEST_ID.CREATE),
    );
  }

  update(request: DocRegisterRequest): Observable<DocRegisterRecord> {
    return this.http.put<DocRegisterRecord, DocRegisterRequest>(
      null,
      request,
      apiDtnn.docRegister.update,
      this.ctx(DOC_REGISTER_REQUEST_ID.UPDATE),
    );
  }

  /** Xóa MỀM: backend đổi Hiệu lực → Hết hiệu lực, giữ bản ghi và tệp. */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.docRegister.delete, {
      ...this.ctx(DOC_REGISTER_REQUEST_ID.DELETE),
      id,
    });
  }

  /** Cây Loại hàng / Tên hàng kèm số chứng thư — số đếm là toàn bộ, không đổi theo bộ lọc. */
  tree(): Observable<DocRegisterTree> {
    return this.http.get<DocRegisterTree>(null, apiDtnn.docRegister.tree, this.ctx(DOC_REGISTER_REQUEST_ID.TREE)).pipe(
      map((tree) => ({
        total: tree?.total ?? 0,
        categories: (tree?.categories ?? []).map((category) => ({ ...category, goods: category.goods ?? [] })),
      })),
    );
  }

  /** Trọn bộ nguồn combobox — nạp một lần cho cả form lẫn lọc nâng cao. */
  options(): Observable<DocRegisterOptions> {
    return this.http
      .get<DocRegisterOptions>(null, apiDtnn.docRegister.options, this.ctx(DOC_REGISTER_REQUEST_ID.OPTIONS))
      .pipe(
        map((options) => ({
          docTypes: options?.docTypes ?? [],
          contracts: options?.contracts ?? [],
          warehouses: options?.warehouses ?? [],
          suppliers: options?.suppliers ?? [],
          inspectionOrgs: options?.inspectionOrgs ?? [],
          goodsCategories: options?.goodsCategories ?? [],
          goods: options?.goods ?? [],
          bidPackages: options?.bidPackages ?? [],
          currentOrgUnitId: options?.currentOrgUnitId ?? null,
          currentOrgUnitName: options?.currentOrgUnitName ?? null,
        })),
      );
  }

  /** "Xuất danh sách" — đúng điều kiện lọc hiện hành, không phân trang; file do backend dựng. */
  exportList(criteria: DocRegisterSearchCriteria): Observable<Blob> {
    const body = { filter: toFilter(criteria) };
    return this.http.post<Blob, typeof body>(null, body, apiDtnn.docRegister.export, {
      ...this.ctx(DOC_REGISTER_REQUEST_ID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }

  /** File Excel mẫu cho "Nhập từ file". */
  downloadTemplate(): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.docRegister.importTemplate, {
      ...this.ctx(DOC_REGISTER_REQUEST_ID.IMPORT_TEMPLATE),
      responseType: 'blob' as 'json',
    });
  }

  /**
   * "Nhập từ file" `.xlsx` / `.xls` — backend đọc cột theo nhãn, nhập từng dòng (trùng số thì ghi đè): dòng DB không nhận
   * báo "Dòng n: lý do", các dòng khác vẫn lưu.
   */
  importFile(file: File): Observable<DocRegisterImportResult> {
    const formData = new FormData();
    formData.append('file', file, file.name);
    return this.http
      .post<DocRegisterImportResult, FormData>(
        null,
        formData,
        apiDtnn.docRegister.import,
        this.ctx(DOC_REGISTER_REQUEST_ID.IMPORT),
      )
      .pipe(
        map((result) => ({
          imported: result?.imported ?? 0,
          skipped: result?.skipped ?? 0,
          errors: result?.errors ?? [],
        })),
      );
  }

  /**
   * Upload MỘT tệp đính kèm thành một DOCUMENT (phần `document` là JSON nên phải là Blob có content-type, không phải
   * chuỗi thuần — `@RequestPart("document")` của Spring cần nó để bind). Backend ghi tệp ĐỒNG BỘ trước khi trả lời nên
   * `documentId` nhận về dùng được ngay để gửi kèm lúc Lưu; việc gắn vào chứng thư do `create`/`update` lo.
   *
   * `documentName` bắt buộc không trống phía backend — dòng chưa nhập Tên tài liệu thì truyền tên tệp.
   */
  uploadDocument(file: File, documentName: string): Observable<DocRegisterUploadedDocument> {
    const formData = new FormData();
    formData.append(
      'document',
      new Blob(
        [
          JSON.stringify({
            documentName: documentName.slice(0, DOC_REGISTER_MAX_LENGTH.documentName),
            documentType: DOC_REGISTER_DOCUMENT_TYPE,
            status: 1,
          }),
        ],
        { type: 'application/json' },
      ),
    );
    formData.append('files', file, file.name);
    return this.http
      .post<UploadedDocumentRow, FormData>(
        null,
        formData,
        apiDtnn.qualityDocument.upload,
        this.ctx(DOC_REGISTER_REQUEST_ID.UPLOAD_DOCUMENT),
      )
      .pipe(
        switchMap((document): Observable<DocRegisterUploadedDocument> => {
          if (document?.documentId == null) {
            return throwError(() => new DocRegisterUploadError('Upload tài liệu không trả về documentId'));
          }
          const stored = document.files?.[0];
          if (stored?.fileId == null) {
            // Backend đã tạo DOCUMENT nhưng KHÔNG lưu được tệp (tệp rỗng / lỗi kho): bỏ tài liệu rỗng đó rồi báo lỗi, không
            // để dòng hiện như đã đính kèm rồi mới vỡ lúc Lưu.
            return this.deleteDocument(document.documentId, true).pipe(
              catchError(() => of(undefined)),
              switchMap(() => throwError(() => new DocRegisterUploadError('Upload tài liệu không lưu được tệp'))),
            );
          }
          return of({
            documentId: document.documentId,
            documentName: document.documentName ?? documentName,
            fileId: stored.fileId,
            fileName: stored.fileName || file.name,
            fileSize: stored.fileSize ?? file.size,
          });
        }),
      );
  }

  /**
   * Xóa một DOCUMENT (kèm tệp). `background` = dọn rác chạy ngầm (bỏ dòng / đóng popup khi chưa lưu): không chặn trang
   * bằng overlay và không bật toast lỗi — người dùng không làm gì để biết mà xử lý.
   */
  deleteDocument(documentId: number, background = false): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.qualityDocument.delete, {
      ...this.ctx(DOC_REGISTER_REQUEST_ID.DELETE_DOCUMENT, { skipLoading: background, skipErrorToast: background }),
      id: documentId,
    });
  }
}
