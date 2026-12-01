import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { saveAs } from 'file-saver';
import { catchError, map, type Observable, of } from 'rxjs';
import type { PreservationBook, PreservationLog } from '../../../quality/preservation-book/dto/preservation-book.dto';
import type { QualityPageResponse } from '../../../quality/shared/dto/quality-common.dto';
import {
  getDocFormCode,
  getDocSignRoles,
  getInspectionKindLabel,
  getPreservationDocTypeName,
  INSPECTION_KIND_ORDER,
  TEN_SO_THEO_DOI_BAO_QUAN,
} from '../constants/preservation-diary.const';
import type {
  PreservationDiarySearchCriteria,
  PreservationDocHistory,
  PreservationLotRecord,
} from '../dto/preservation-diary.dto';

export const PRESERVATION_DIARY_REQUEST_ID = {
  SEARCH_LOTS: 'QUALITY_PRESERVATION_DIARY_SEARCH_LOTS',
  LOGS: 'QUALITY_PRESERVATION_DIARY_LOGS',
  DOC_HEADER_SEARCH: 'QUALITY_PRESERVATION_DIARY_DOC_HEADER_SEARCH',
} as const;

@Injectable()
export class PreservationDiaryService {
  private readonly http = inject(AppHttpApiService);

  private ctx(requestId: string) {
    return { context: new HttpContext().set(HttpApiService.REQUEST_ID, requestId) };
  }

  /**
   * Bảng 1: Danh sách Lô hàng lưu kho.
   * Truy vấn từ bảng PRESERVATION_BOOK (`/inventory/api/preservation-book/search`),
   * mỗi bản ghi là một lô hàng lưu kho có sổ theo dõi bảo quản (M05-HD).
   */
  searchLots(
    criteria: PreservationDiarySearchCriteria,
    pageIndex: number,
    pageSize: number,
  ): Observable<QualityPageResponse<PreservationLotRecord>> {
    const isLeaf =
      criteria.locationLevel === 'NGAN_KHO' ||
      criteria.locationLevel === 'LO_KHO' ||
      criteria.locationLevel === 'NGAN_LO' ||
      criteria.locationLevel === 'COMPARTMENT' ||
      criteria.locationLevel === 'LOT';

    const filter = {
      keyword: criteria.quickKeyword?.trim() || undefined,
      // Nút lá (Ngăn / Lô): truyền warehouseId.
      // Nút nhánh (Cục, Chi cục, Điểm kho, Nhà kho): truyền siteId để BE gom toàn bộ nút con qua selfAndDescendantIds.
      siteId: isLeaf ? null : criteria.locationId ?? null,
      warehouseId: isLeaf ? criteria.locationId ?? null : null,
      goodsCategoryIds: criteria.goodsCategoryId ? [criteria.goodsCategoryId] : null,
      goodsName: criteria.goodsName?.trim() || undefined,
      fromDate: criteria.fromDate ?? null,
      toDate: criteria.toDate ?? null,
      docTypeCode: criteria.docType || undefined,
      inspectionKind: criteria.inspectionKind || undefined,
    };

    const body = {
      filter,
      pagination: { page: pageIndex + 1, size: pageSize },
      sorts: [{ field: 'createdAt', direction: 'DESC' }],
    };

    return this.http
      .post<QualityPageResponse<PreservationBook>, typeof body>(
        null,
        body,
        apiDtnn.preservationBook.search,
        this.ctx(PRESERVATION_DIARY_REQUEST_ID.SEARCH_LOTS),
      )
      .pipe(
        map((res) => ({
          content: (res?.content ?? []).map((book) => this.mapBookToLotRecord(book)),
          totalElements: res?.totalElements ?? 0,
          totalPages: res?.totalPages ?? 0,
          pageSize: res?.pageSize ?? pageSize,
        })),
        catchError((err) => {
          console.warn('[PreservationDiaryService] Lỗi truy vấn PRESERVATION_BOOK:', err);
          return of({ content: [], totalElements: 0, totalPages: 0, pageSize });
        }),
      );
  }

  /**
   * Bảng 2: Lịch sử biên bản/phiếu của một lô hàng.
   * Gom dữ liệu từ:
   * 1. PRESERVATION_LOG (`/inventory/api/preservation-book/{id}/logs`)
   * 2. DOC_HEADER (`/config-engine/api/business-minutes/search` - 17 loại chứng từ QLCL)
   */
  getDocHistoryOfLot(lotId: number, criteria: PreservationDiarySearchCriteria): Observable<PreservationDocHistory[]> {
    return this.http
      .get<PreservationDocHistory[]>(null, apiDtnn.preservationBook.docHistory, {
        ...this.ctx(PRESERVATION_DIARY_REQUEST_ID.DOC_HEADER_SEARCH),
        id: lotId,
      })
      .pipe(
        map((docs) => {
          const mapped = (docs ?? [])
            .filter((doc) => {
              // Nghiệp vụ §169: Bảng lịch sử CHỈ hiển thị chứng từ Đã duyệt
              if (doc.approvalStatus && doc.approvalStatus !== 'DaDuyet') {
                return false;
              }
              if (criteria.docType) {
                const codeMatch = doc.docTypeCode?.toUpperCase() === criteria.docType.toUpperCase();
                const nameMatch = doc.docType?.toUpperCase() === criteria.docType.toUpperCase();
                if (!(codeMatch || nameMatch)) {
                  return false;
                }
              }
              if (criteria.inspectionKind) {
                if (!this.matchesInspectionKind(doc.inspectionKind, criteria.inspectionKind)) {
                  return false;
                }
              }
              return true;
            })
            .map((doc) => {
              const docTypeCode = doc.docTypeCode || '';
              // Nghiệp vụ: Lấy tên loại chứng từ từ bảng DOC_TYPE; nếu không có thì giữ nguyên mã code
              const docName = getPreservationDocTypeName(docTypeCode, doc.docType);
              const inspectionKindLabel = getInspectionKindLabel(doc.inspectionKind);
              return {
                ...doc,
                inspectionKind: inspectionKindLabel,
                docType: docName,
                formCode: getDocFormCode(docName),
                signRoles: getDocSignRoles(docName),
              };
            });
          return this.sortDocs(mapped);
        }),
        catchError((err) => {
          console.warn('[PreservationDiaryService] Lỗi nạp lịch sử chứng từ của lô:', err);
          return of([]);
        }),
      );
  }

  private matchesInspectionKind(docKind?: string | null, filterKind?: string | null): boolean {
    if (!filterKind) {
      return true;
    }
    if (!docKind) {
      return false;
    }
    const dk = docKind.trim().toLowerCase();
    const fk = filterKind.trim().toLowerCase();
    if (dk === fk) {
      return true;
    }

    // Ánh xạ chuẩn hoá mã số AP_DOMAIN sang nhãn tiếng Việt
    const mapCodeToLabel: Record<string, string> = {
      '0': 'trước khi nhập kho',
      '1': 'sau khi nhập kho',
      '2': 'định kỳ',
      '3': 'đột xuất',
      '4': 'trước khi xuất kho',
      '5': 'sau khi xuất kho',
      '6': 'sau khi nhập tạm',
      '7': 'trước khi hết hạn lưu kho',
    };

    const normalizedFk = mapCodeToLabel[fk] || fk;
    const normalizedDk = mapCodeToLabel[dk] || dk;

    if (normalizedFk === normalizedDk) {
      return true;
    }

    // Chuẩn hoá định kỳ / đột xuất
    const isFilterDinhKy = normalizedFk === 'dinh_ky' || normalizedFk === 'định kỳ' || normalizedFk === 'periodic';
    const isDocDinhKy = normalizedDk === 'dinh_ky' || normalizedDk === 'định kỳ' || normalizedDk === 'periodic';
    if (isFilterDinhKy && isDocDinhKy) {
      return true;
    }

    const isFilterDotXuat = normalizedFk === 'dot_xuat' || normalizedFk === 'đột xuất' || normalizedFk === 'adhoc';
    const isDocDotXuat = normalizedDk === 'dot_xuat' || normalizedDk === 'đột xuất' || normalizedDk === 'adhoc';
    if (isFilterDotXuat && isDocDotXuat) {
      return true;
    }

    return false;
  }

  /**
   * Popup Xem trước Sổ theo dõi bảo quản (M05-HD):
   * Lấy toàn bộ nhật ký ghi chép của sổ từ PRESERVATION_LOG.
   */
  getPreservationBookLogs(
    lotId: number,
    criteria: PreservationDiarySearchCriteria,
  ): Observable<PreservationDocHistory[]> {
    return this.fetchPreservationLogs(lotId).pipe(
      map((logs) => {
        const filtered = logs.filter((doc) => {
          if (criteria.inspectionKind && doc.inspectionKind !== criteria.inspectionKind) {
            return false;
          }
          if (criteria.approvalStatus && doc.approvalStatus !== criteria.approvalStatus) {
            return false;
          }
          if (criteria.fromDate && (!doc.docDate || doc.docDate < criteria.fromDate)) {
            return false;
          }
          if (criteria.toDate && (!doc.docDate || doc.docDate > criteria.toDate)) {
            return false;
          }
          return true;
        });
        return filtered.sort((a, b) => (a.docDate || '').localeCompare(b.docDate || ''));
      }),
      catchError(() => of([])),
    );
  }

  /**
   * Xuất Excel dữ liệu 2 cấp ghép phẳng theo đặc tả tra-cuu-nhat-ky-bao-quan.md:145.
   * Gọi API Backend sinh file .xlsx chuẩn bằng Apache POI.
   */
  exportExcel(criteria: PreservationDiarySearchCriteria): void {
    const isLeaf =
      criteria.locationLevel === 'NGAN_KHO' ||
      criteria.locationLevel === 'LO_KHO' ||
      criteria.locationLevel === 'NGAN_LO' ||
      criteria.locationLevel === 'COMPARTMENT' ||
      criteria.locationLevel === 'LOT';

    const filter = {
      keyword: criteria.quickKeyword?.trim() || undefined,
      siteId: isLeaf ? null : criteria.locationId ?? null,
      warehouseId: isLeaf ? criteria.locationId ?? null : null,
      goodsCategoryIds: criteria.goodsCategoryId ? [criteria.goodsCategoryId] : null,
      goodsName: criteria.goodsName?.trim() || undefined,
      fromDate: criteria.fromDate ?? null,
      toDate: criteria.toDate ?? null,
      docTypeCode: criteria.docType ?? null,
      checkType: criteria.inspectionKind ?? null,
    };

    const body = {
      filter,
      sorts: [{ field: 'createdAt', direction: 'DESC' }],
    };

    this.http
      .post<Blob, typeof body>(
        null,
        body,
        apiDtnn.preservationBook.diaryExport,
        {
          responseType: 'blob' as 'json',
          ...this.ctx(PRESERVATION_DIARY_REQUEST_ID.SEARCH_LOTS),
        },
      )
      .subscribe({
        next: (blob: Blob) => {
          saveAs(blob, 'nhat-ky-bao-quan.xlsx');
        },
        error: (err) => console.error('[PreservationDiaryService] Lỗi xuất Excel từ Backend:', err),
      });
  }

  /**
   * Xuất PDF dữ liệu 2 cấp ghép phẳng theo đặc tả tra-cuu-nhat-ky-bao-quan.md:144.
   * Tên file nhat-ky-bao-quan.pdf.
   */
  exportPdf(criteria: PreservationDiarySearchCriteria): void {
    const isLeaf =
      criteria.locationLevel === 'NGAN_KHO' ||
      criteria.locationLevel === 'LO_KHO' ||
      criteria.locationLevel === 'NGAN_LO' ||
      criteria.locationLevel === 'COMPARTMENT' ||
      criteria.locationLevel === 'LOT';

    const filter = {
      keyword: criteria.quickKeyword?.trim() || undefined,
      siteId: isLeaf ? null : criteria.locationId ?? null,
      warehouseId: isLeaf ? criteria.locationId ?? null : null,
      goodsCategoryIds: criteria.goodsCategoryId ? [criteria.goodsCategoryId] : null,
      goodsName: criteria.goodsName?.trim() || undefined,
      fromDate: criteria.fromDate ?? null,
      toDate: criteria.toDate ?? null,
      docTypeCode: criteria.docType ?? null,
      checkType: criteria.inspectionKind ?? null,
    };

    const body = {
      filter,
      sorts: [{ field: 'createdAt', direction: 'DESC' }],
    };

    this.http
      .post<Blob, typeof body>(
        null,
        body,
        apiDtnn.preservationBook.diaryExportPdf,
        {
          responseType: 'blob' as 'json',
          ...this.ctx(PRESERVATION_DIARY_REQUEST_ID.SEARCH_LOTS),
        },
      )
      .subscribe({
        next: (blob: Blob) => {
          saveAs(blob, 'nhat-ky-bao-quan.pdf');
        },
        error: (err) => console.error('[PreservationDiaryService] Lỗi xuất PDF từ Backend:', err),
      });
  }

  /** Xem trước văn bản biên bản/phiếu (DOC_HEADER) chính thức từ Backend dạng PDF */
  previewDoc(id: number): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.importDoc.businessMinutes.renderFile, {
      id,
      params: { attachment: 'false', view: 'true' },
      ...this.ctx('DOC_PREVIEW'),
      responseType: 'blob' as 'json',
    });
  }

  /** Xem trước Sổ theo dõi bảo quản (M05-HD) chính thức từ Backend dạng PDF */
  renderBookPdf(id: number): Observable<Blob> {
    return this.http.get<Blob>(null, `${apiDtnn.preservationBook.render}?attachment=false`, {
      id,
      ...this.ctx('BOOK_RENDER'),
      responseType: 'blob' as 'json',
    });
  }

  // ==================== CÁC HÀM TRUY VẤN & ÁNH XẠ NỘI BỘ ====================

  private mapBookToLotRecord(book: PreservationBook): PreservationLotRecord {
    return {
      id: book.id ?? 0,
      code: book.bookNo || '',
      bookNo: book.bookNo || '—',
      branchName: book.branchName || '—',
      siteName: book.siteName || '—',
      buildingName: book.buildingName || '—',
      lotName: book.lotName || book.binName || book.compartmentName || '—',
      goodsCategoryId: book.goodsCategoryId ?? 0,
      goodsCategoryName: book.goodsCategoryName || '—',
      goodsId: book.goodsId ?? 0,
      goodsName: book.goodsName || '—',
      qty: book.qty ?? null, // KHÔNG fallback về 0
      uom: book.uom ? book.uom.trim() : null, // KHÔNG fallback về 'tấn' hay 'kg'
      importDate: book.importFromDate || '',
      importFromDate: book.importFromDate || null,
      importToDate: book.importToDate || null,
      keeper: book.keeper || null,
      preservationMethod: book.preservationMethod || null,
      contractNo: book.contractNo || '—',
      totalDocCount: book.totalDocCount ?? book.logCount ?? 0,
    };
  }

  private fetchPreservationLogs(bookId: number): Observable<PreservationDocHistory[]> {
    return this.http
      .get<PreservationLog[]>(null, apiDtnn.preservationBook.logs, {
        ...this.ctx(PRESERVATION_DIARY_REQUEST_ID.LOGS),
        id: bookId,
      })
      .pipe(
        map((logs) =>
          (logs ?? []).map((log) => {
            const isAdHoc = log.checkType === 'DOT_XUAT';
            return {
              id: log.id ?? 0,
              lotId: bookId,
              inspectionKind: isAdHoc ? 'Đột xuất' : 'Định kỳ',
              docType: TEN_SO_THEO_DOI_BAO_QUAN,
              docTypeCode: 'STD',
              docNo: `STD-${bookId}`,
              docDate: log.logDate ? log.logDate.slice(0, 10) : '',
              creator: log.performer || '—',
              creatorPosition: log.performerPosition || '—',
              approvalStatus: 'DaDuyet',
              subsystem: 'Sổ theo dõi bảo quản',
              formCode: 'M05-HD',
              signRoles: getDocSignRoles(TEN_SO_THEO_DOI_BAO_QUAN),
              content: log.content || '',
              result: log.result || '',
              incidentHandling: log.incidentHandling || null,
              signed: !!log.signed,
              signerName: log.signerName || null,
              criteria: (log.items ?? []).map((item) => ({
                name: item.criteriaName || '',
                standard: item.requirement || '',
              })),
            };
          }),
        ),
      );
  }

  private sortDocs(docs: PreservationDocHistory[]): PreservationDocHistory[] {
    return [...docs].sort((a, b) => {
      const orderA = INSPECTION_KIND_ORDER[a.inspectionKind] ?? 999;
      const orderB = INSPECTION_KIND_ORDER[b.inspectionKind] ?? 999;

      if (orderA !== orderB) {
        return orderA - orderB;
      }
      return (a.docDate || '').localeCompare(b.docDate || '');
    });
  }
}
