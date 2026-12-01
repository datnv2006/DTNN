import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { DocumentDynamicService } from '@features/document-dynamic/services/document-dynamic.service';
import { APPROVAL_STATUS_DOMAIN_TYPE } from '../constants/document-management.const';
import { forkJoin, map, type Observable, of, switchMap } from 'rxjs';
import type {
  DocumentManagement,
  DocumentManagementPage,
  DocumentManagementSearchCriteria,
} from '../dto/document-management.dto';

export const DOCUMENT_MANAGEMENT_REQUEST_ID = {
  SEARCH: 'DOCUMENT_MANAGEMENT_SEARCH',
  DON_VI: 'DOCUMENT_MANAGEMENT_DON_VI',
  APPROVAL_STATUS: 'DOCUMENT_MANAGEMENT_APPROVAL_STATUS',
} as const;

/** Trang tối đa BE chấp nhận (`DocumentManagementServiceImpl.MAX_PAGE_SIZE`) — "Xuất danh sách" đọc từng trang cỡ này. */
const EXPORT_PAGE_SIZE = 200;

interface DocumentManagementPageResponse {
  content: DocumentManagement[];
  totalElements: number;
}

/**
 * Dữ liệu danh sách văn bản — gọi config-engine-service `/document-management` (xem `apiDtnn.documentManagement`), gộp quyết
 * định/công văn nhập `QDNH` và quyết định xuất `QDXH`.
 *
 * Chỉ ĐỌC. Lập / sửa / xem chi tiết đi qua form chứng từ động; xóa dùng API chứng từ động
 * ({@link DocumentDynamicService.deleteDocument}). Lỗi nghiệp vụ (400) do BE trả được toast toàn cục (`ExceptionHandler`),
 * không bắt lại ở đây.
 */
@Injectable()
export class DocumentManagementService {
  private readonly http = inject(AppHttpApiService);
  private readonly dynamicService = inject(DocumentDynamicService);

  private ctx(id: string): HttpContext {
    return new HttpContext().set(HttpApiService.REQUEST_ID, id);
  }

  search(
    criteria: DocumentManagementSearchCriteria,
    page: number,
    pageSize: number,
  ): Observable<DocumentManagementPage> {
    const body = { filter: criteria, pagination: { page, size: pageSize } };
    return this.http
      .post<DocumentManagementPageResponse, typeof body>(null, body, apiDtnn.documentManagement.search, {
        context: this.ctx(DOCUMENT_MANAGEMENT_REQUEST_ID.SEARCH),
      })
      .pipe(map((res) => ({ content: res?.content ?? [], totalElements: res?.totalElements ?? 0 })));
  }

  /** Toàn bộ kết quả sau lọc, không phân trang — dùng cho xuất danh sách (đọc từng trang tối đa 200 dòng). */
  searchAll(criteria: DocumentManagementSearchCriteria): Observable<DocumentManagement[]> {
    return this.search(criteria, 1, EXPORT_PAGE_SIZE).pipe(
      switchMap((first) => {
        const pages = Math.ceil(first.totalElements / EXPORT_PAGE_SIZE);
        if (pages <= 1) {
          return of(first.content);
        }
        const rest = Array.from({ length: pages - 1 }, (_, i) => this.search(criteria, i + 2, EXPORT_PAGE_SIZE));
        return forkJoin(rest).pipe(map((others) => [first.content, ...others.map((o) => o.content)].flat()));
      }),
    );
  }

  /** Đơn vị ban hành đã dùng — gợi ý cho bộ lọc. */
  listDonVi(): Observable<string[]> {
    return this.http
      .get<string[]>(null, apiDtnn.documentManagement.donVi, {
        context: this.ctx(DOCUMENT_MANAGEMENT_REQUEST_ID.DON_VI),
      })
      .pipe(map((names) => (Array.isArray(names) ? names : [])));
  }

  /** Danh mục trạng thái duyệt đang hiệu lực (mã → tên), để hiện tên cho mã ngoài 5 trạng thái cố định (Hết hiệu lực). */
  listApprovalStatuses(): Observable<{ value: string; label: string }[]> {
    return this.http
      .get<Array<{ code: string; name: string }>>(null, apiDtnn.apDomain.byTypeActive, {
        context: this.ctx(DOCUMENT_MANAGEMENT_REQUEST_ID.APPROVAL_STATUS),
        type: APPROVAL_STATUS_DOMAIN_TYPE,
      })
      .pipe(map((rows) => (rows ?? []).map((d) => ({ value: d.code, label: d.name || d.code }))));
  }

  /** Xóa mềm qua API chứng từ động — BE chỉ cho xóa bản Dự thảo chưa thực hiện. */
  delete(id: number): Observable<void> {
    return this.dynamicService.deleteDocument(id);
  }
}
