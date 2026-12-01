import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable, catchError, forkJoin, map, of, switchMap } from 'rxjs';
import type { QualityOption, QualityPageResponse } from '../../shared/dto/quality-common.dto';
import { QualityOptionService } from '../../shared/services/quality-option.service';
import {
  QUALITY_CRITERIA_OBJECT_TYPE,
  QUALITY_CRITERIA_REQUEST_ID,
} from '../constants/quality-criteria.const';
import type {
  QualityCriteriaAttachmentRow,
  QualityCriteriaImportResult,
  QualityCriteriaItem,
  QualityCriteriaSearchCriteria,
  QualityCriteriaSearchParams,
  QualityCriteriaSet,
  QualityCriteriaSetRequest,
} from '../dto/quality-criteria.dto';

/**
 * Bản ghi thô của backend: khóa chính tên `criteriaSetId`, không phải `id`.
 *
 * Chỉ khác đúng một field nên map tay ngay trong service thay vì dựng thêm bộ DTO `Api*` riêng.
 */
type QualityCriteriaSetApiItem = Omit<QualityCriteriaSet, 'id'> & { criteriaSetId?: number; id?: number };
type QualityCriteriaItemApi = Omit<QualityCriteriaItem, 'id'> & { itemId?: number; id?: number };

/** Một tài liệu trả về từ `/documents/by-object` (`DocumentRes`). */
interface DocumentApiRow {
  documentId?: number;
  documentName?: string | null;
  description?: string | null;
  files?: { fileId?: number; fileName?: string | null }[];
}

/** Vai trò liên kết trong `DOCUMENT_LINK.LINK_ROLE` cho khối "Tài liệu đính kèm". */
const ATTACHMENT_LINK_ROLE = 'ATTACHMENT';

const normalizeText = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : undefined;
};

/**
 * `criteriaSetId` (backend) -> `id` (FE); giữ nguyên mọi field còn lại.
 *
 * Cột "Người cập nhật" là người ghi lần cuối (md: "Hệ thống tự ghi mỗi lần Lưu"): bộ mới tạo chưa qua lần sửa nào mà
 * `updatedBy` còn rỗng thì lấy người tạo — cùng quy tắc file xuất — để ô không trống.
 */
const toSet = (row: QualityCriteriaSetApiItem): QualityCriteriaSet => ({
  ...row,
  id: row.criteriaSetId ?? row.id ?? 0,
  updatedBy: row.updatedBy ?? row.createdBy ?? null,
  preservationMethods: row.preservationMethods ?? [],
});

const toItem = (row: QualityCriteriaItemApi): QualityCriteriaItem => ({
  ...row,
  id: row.itemId ?? row.id,
  name: row.name ?? '',
});

/** Một document (kèm tệp đầu tiên của nó) -> một dòng của lưới "Tài liệu đính kèm". */
const toAttachmentRow = (row: DocumentApiRow, index: number): QualityCriteriaAttachmentRow => {
  const file = (row.files ?? [])[0];
  return {
    key: `ATT-${row.documentId ?? index}`,
    documentId: row.documentId ?? null,
    fileId: file?.fileId ?? null,
    description: row.description ?? row.documentName ?? '',
    fileName: file?.fileName ?? '',
    file: null,
  };
};

/**
 * FE -> backend: trả lại tên khóa chính `criteriaSetId`, chuẩn hóa khoảng trắng.
 *
 * KHÔNG gửi `status`, `goodsCategoryName`, `goodsName`: backend tự tính/tự tra (trạng thái suy từ
 * ngày hết hiệu lực, tên suy từ khóa). Gửi lên chỉ tạo cảm giác sai là client điều khiển được.
 */
const toSetPayload = (data: QualityCriteriaSetRequest): Record<string, unknown> => ({
  criteriaSetId: data.id ?? null,
  criteriaCode: normalizeText(data.criteriaCode) ?? '',
  criteriaSetName: normalizeText(data.criteriaSetName) ?? '',
  criteriaGroup: data.criteriaGroup ?? null,
  goodsCategoryId: data.goodsCategoryId ?? null,
  goodsId: data.goodsId ?? null,
  warehouseTypeId: data.warehouseTypeId ?? null,
  applyScope: data.applyScope ?? null,
  riceType: data.riceType ?? null,
  brokenRate: data.brokenRate ?? null,
  effectiveDate: data.effectiveDate ?? null,
  expiryDate: data.expiryDate ?? null,
  legalDoc: normalizeText(data.legalDoc) ?? null,
  note: normalizeText(data.note) ?? null,
  preservationMethods: data.preservationMethods ?? [],
});

/**
 * FE -> backend cho một dòng chỉ tiêu.
 *
 * KHÔNG gửi `regulationName` (nhãn hiển thị, FE tự tra) và không có `sortOrder`: bảng
 * `QUALITY_CRITERIA_ITEM` không có 2 cột đó — thứ tự dòng chính là thứ tự trong mảng gửi lên.
 */
const toItemPayload = (row: QualityCriteriaItem): Record<string, unknown> => ({
  itemId: row.id ?? null,
  criteriaSetId: row.criteriaSetId ?? null,
  sectionTitle: normalizeText(row.sectionTitle) ?? null,
  sectionType: row.sectionType ?? null,
  itemCode: normalizeText(row.itemCode) ?? null,
  name: normalizeText(row.name) ?? '',
  requirement: normalizeText(row.requirement) ?? null,
  uom: normalizeText(row.uom) ?? null,
  testMethod: normalizeText(row.testMethod) ?? null,
  specValue: row.specValue ?? null,
  condition: row.condition ?? null,
  limit1: row.limit1 ?? null,
  limit2: row.limit2 ?? null,
  regulationTypeId: row.regulationTypeId ?? null,
  ruleType: row.ruleType ?? null,
  ruleMin: row.ruleMin ?? null,
  ruleMax: row.ruleMax ?? null,
  ruleVal: row.ruleVal ?? null,
  ruleBase: row.ruleBase ?? null,
  ruleTol: row.ruleTol ?? null,
  note: normalizeText(row.note) ?? null,
});

/**
 * Gọi API bộ chỉ tiêu chất lượng của `inventory-service` (`/inventory/api/quality-criteria/sets/*`)
 * và phần tài liệu đính kèm (`/inventory/api/documents/*`).
 *
 * Dùng CHUNG cho màn "Chỉ tiêu chất lượng" và "Chỉ tiêu kho": hai màn chỉ khác `criteriaGroup` mà
 * facade đã ép vào filter trước khi gọi, nên ở đây không có nhánh rẽ theo màn.
 */
@Injectable()
export class QualityCriteriaService {
  private readonly http = inject(AppHttpApiService);
  /** Danh mục QCVN-TCVN — để tra nhãn "Tiêu chuẩn áp dụng" cho lưới chỉ tiêu (DB chỉ lưu khóa). */
  private readonly optionService = inject(QualityOptionService);
  /**
   * Nhập từ file đi thẳng `HttpClient`: `AppHttpApiService` bóc `response.data` nên không dùng lại
   * được cho phần đa dạng response, còn multipart thì phải giữ nguyên boundary do trình duyệt đặt.
   */
  private readonly httpClient = inject(HttpClient);

  private ctx(requestId: string) {
    return { context: new HttpContext().set(HttpApiService.REQUEST_ID, requestId) };
  }

  search(params: QualityCriteriaSearchParams): Observable<QualityPageResponse<QualityCriteriaSet>> {
    const body = {
      filter: {
        keyword: normalizeText(params.keyword),
        criteriaGroup: params.criteriaGroup ?? null,
        goodsCategoryId: params.goodsCategoryId ?? null,
        goodsId: params.goodsId ?? null,
        // Giữ nguyên mảng rỗng (khác null): backend hiểu rỗng là "node không có hàng nào" chứ không phải "không lọc".
        goodsIds: params.goodsIds ?? null,
        applyScope: params.applyScope ?? null,
        status: params.status ?? null,
      },
      pagination: { page: params.page, size: params.pageSize },
      // Chỉ gửi cột người dùng chọn. KHÔNG gửi kèm sort phá hòa: khóa chính mỗi bảng một tên
      // (`criteriaSetId`, `bookId`, `docHeaderId`…) nên FE đoán sẽ ném
      // "No property 'id' found for type ..." — backend tự nối khóa của nó.
      sorts: [
        { field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() },
      ],
    };
    return this.http
      .post<QualityPageResponse<QualityCriteriaSetApiItem>, typeof body>(
        null,
        body,
        apiDtnn.qualityCriteriaSet.search,
        this.ctx(QUALITY_CRITERIA_REQUEST_ID.SEARCH),
      )
      .pipe(
        map((res) => ({
          content: (res?.content ?? []).map(toSet),
          totalElements: res?.totalElements ?? 0,
          totalPages: res?.totalPages ?? 0,
          pageSize: res?.pageSize ?? params.pageSize,
        })),
      );
  }

  getById(id: number): Observable<QualityCriteriaSet> {
    return this.http
      .get<QualityCriteriaSetApiItem>(null, apiDtnn.qualityCriteriaSet.byId, {
        ...this.ctx(QUALITY_CRITERIA_REQUEST_ID.BY_ID),
        id,
      })
      .pipe(map(toSet));
  }

  create(data: QualityCriteriaSetRequest): Observable<QualityCriteriaSet> {
    return this.http
      .post<QualityCriteriaSetApiItem, Record<string, unknown>>(
        null,
        toSetPayload(data),
        apiDtnn.qualityCriteriaSet.create,
        this.ctx(QUALITY_CRITERIA_REQUEST_ID.CREATE),
      )
      .pipe(map(toSet));
  }

  update(data: QualityCriteriaSetRequest): Observable<QualityCriteriaSet> {
    return this.http
      .put<QualityCriteriaSetApiItem, Record<string, unknown>>(
        null,
        toSetPayload(data),
        apiDtnn.qualityCriteriaSet.update,
        this.ctx(QUALITY_CRITERIA_REQUEST_ID.UPDATE),
      )
      .pipe(map(toSet));
  }

  save(data: QualityCriteriaSetRequest): Observable<QualityCriteriaSet> {
    return data.id ? this.update(data) : this.create(data);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.qualityCriteriaSet.delete, {
      ...this.ctx(QUALITY_CRITERIA_REQUEST_ID.DELETE),
      id,
    });
  }

  /** Danh sách dòng chỉ tiêu của một bộ — nguồn cho panel bung dưới bảng master. */
  items(criteriaSetId: number): Observable<QualityCriteriaItem[]> {
    return this.withRegulationNames(
      this.http
        .get<QualityCriteriaItemApi[]>(null, apiDtnn.qualityCriteriaSet.items, {
          ...this.ctx(QUALITY_CRITERIA_REQUEST_ID.ITEMS),
          id: criteriaSetId,
        })
        .pipe(map((rows) => (rows ?? []).map(toItem))),
    );
  }

  /**
   * Lưu TOÀN BỘ lưới chỉ tiêu của một bộ trong 1 request.
   *
   * Backend thay cả tập (dòng không còn trong payload bị xóa) nên đừng tách thành nhiều lời gọi
   * lẻ từng dòng: gọi lẻ thì dòng người dùng vừa xóa vẫn nằm lại trong DB mà UI không báo gì.
   * Thứ tự dòng = thứ tự mảng: bảng không có cột thứ tự, backend insert lần lượt theo id tăng.
   */
  saveItems(criteriaSetId: number, rows: QualityCriteriaItem[]): Observable<QualityCriteriaItem[]> {
    const body = rows.map((row) => toItemPayload({ ...row, criteriaSetId }));
    return this.withRegulationNames(
      this.http
        .put<QualityCriteriaItemApi[], typeof body>(null, body, apiDtnn.qualityCriteriaSet.items, {
          ...this.ctx(QUALITY_CRITERIA_REQUEST_ID.SAVE_ITEMS),
          id: criteriaSetId,
        })
        .pipe(map((res) => (res ?? []).map(toItem))),
    );
  }

  /**
   * Bơm nhãn "Tiêu chuẩn áp dụng" vào lưới: DB chỉ lưu khóa `REGULATION_TYPE_ID`, người dùng cần
   * thấy tên. Tra từ danh mục QCVN-TCVN (cache theo màn). Danh mục lỗi thì vẫn trả lưới — nhãn rơi
   * về `TEST_METHOD` của dòng cũ hoặc rỗng — không để lưới chỉ tiêu chết theo một API phụ.
   */
  private withRegulationNames(rows$: Observable<QualityCriteriaItem[]>): Observable<QualityCriteriaItem[]> {
    const regulations = this.optionService
      .regulationTypes()
      .pipe(catchError(() => of([] as QualityOption<number>[])));
    return forkJoin([rows$, regulations]).pipe(
      map(([rows, regulations]) => {
        const names = new Map(regulations.map((option) => [option.value, option.label]));
        return rows.map((row) => ({
          ...row,
          regulationName:
            (row.regulationTypeId != null ? names.get(row.regulationTypeId) : undefined) ?? row.testMethod ?? null,
        }));
      }),
    );
  }

  // ----- Nhập / xuất Excel --------------------------------------------------------------------

  /**
   * Xuất danh sách theo điều kiện lọc hiện tại.
   *
   * KHÔNG gửi phân trang: backend xuất trọn kết quả lọc. Gửi `pageSize: 9999` như vài màn cũ đang
   * làm chỉ là vá tạm — bộ dữ liệu vượt 9999 dòng là file thiếu mà không ai biết.
   */
  exportList(criteria: QualityCriteriaSearchCriteria): Observable<Blob> {
    const body = {
      filter: {
        keyword: normalizeText(criteria.keyword),
        criteriaGroup: criteria.criteriaGroup ?? null,
        goodsCategoryId: criteria.goodsCategoryId ?? null,
        goodsId: criteria.goodsId ?? null,
        // Xuất cả node cây đang chọn (md: "Tải Excel dữ liệu hiện có theo điều kiện lọc, gồm cả node cây").
        goodsIds: criteria.goodsIds ?? null,
        applyScope: criteria.applyScope ?? null,
        status: criteria.status ?? null,
      },
    };
    return this.http.post<Blob, typeof body>(null, body, apiDtnn.qualityCriteriaSet.export, {
      ...this.ctx(QUALITY_CRITERIA_REQUEST_ID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }

  /** File mẫu cho chức năng nhập — `criteriaGroup` quyết định bộ cột (KHO có thêm Hình thức bảo quản). */
  importTemplate(criteriaGroup: string): Observable<Blob> {
    // `HttpApiService` chỉ thay placeholder `{key}` có sẵn trong URL, KHÔNG tự thêm query param —
    // truyền `criteriaGroup` trong options mà URL không có `{criteriaGroup}` thì backend không nhận.
    return this.http.get<Blob>(null, `${apiDtnn.qualityCriteriaSet.importTemplate}?criteriaGroup={criteriaGroup}`, {
      ...this.ctx(QUALITY_CRITERIA_REQUEST_ID.IMPORT_TEMPLATE),
      criteriaGroup,
      responseType: 'blob' as 'json',
    });
  }

  /**
   * Nhập từ file .xlsx vào nhóm của màn đang mở; backend trả số dòng ghi được kèm lý do bỏ qua.
   *
   * Không gửi `criteriaGroup` thì backend coi là bộ của HÀNG — nhập ở màn Chỉ tiêu kho sẽ rơi sang
   * màn Chỉ tiêu chất lượng.
   */
  importFile(file: File, criteriaGroup: string): Observable<QualityCriteriaImportResult> {
    const formData = new FormData();
    formData.append('file', file, file.name);
    formData.append('criteriaGroup', criteriaGroup);
    return this.httpClient
      .post<{ data?: QualityCriteriaImportResult } | QualityCriteriaImportResult>(
        apiDtnn.qualityCriteriaSet.import,
        formData,
        { context: new HttpContext().set(HttpApiService.REQUEST_ID, QUALITY_CRITERIA_REQUEST_ID.IMPORT) },
      )
      .pipe(
        map((res) => {
          const result = ((res as { data?: QualityCriteriaImportResult })?.data ??
            res) as QualityCriteriaImportResult;
          return { imported: result?.imported ?? 0, skipped: result?.skipped ?? 0, errors: result?.errors ?? [] };
        }),
      );
  }

  // ----- Tài liệu đính kèm --------------------------------------------------------------------
  // Dùng hạ tầng DOCUMENT/DOCUMENT_FILE/DOCUMENT_LINK sẵn có thay vì dựng bảng riêng: mỗi dòng
  // đính kèm là 1 DOCUMENT gắn vào bộ chỉ tiêu qua (OBJECT_TYPE, OBJECT_ID).

  /** Đọc các dòng đính kèm đã lưu của một bộ chỉ tiêu. */
  attachments(criteriaSetId: number): Observable<QualityCriteriaAttachmentRow[]> {
    return this.http
      .get<DocumentApiRow[]>(null, apiDtnn.qualityDocument.byObject, {
        ...this.ctx(QUALITY_CRITERIA_REQUEST_ID.ATTACHMENTS),
        objectType: QUALITY_CRITERIA_OBJECT_TYPE,
        objectId: criteriaSetId,
        role: ATTACHMENT_LINK_ROLE,
      })
      .pipe(map((rows) => (rows ?? []).map(toAttachmentRow)));
  }

  /**
   * Đồng bộ khối đính kèm sau khi đã lưu bộ chỉ tiêu.
   *
   * Chỉ xử lý phần CHÊNH LỆCH: dòng mới thì upload + link, dòng bị bỏ thì xóa document. Không xóa
   * sạch rồi tải lại tất cả — làm vậy là bắt người dùng chọn lại mọi tệp cũ chỉ vì sửa một ô chữ.
   *
   * Backend không có API nào nhận file kèm bản ghi nghiệp vụ trong 1 nhịp (phải upload ra DOCUMENT
   * rồi link), nên hàm này CHỈ gọi được sau khi bộ chỉ tiêu đã có id — màn thêm mới phải lưu trước.
   *
   * @param removedDocumentIds id các document người dùng đã xóa khỏi lưới trong phiên sửa này.
   */
  syncAttachments(
    criteriaSetId: number,
    rows: QualityCriteriaAttachmentRow[],
    removedDocumentIds: number[],
  ): Observable<QualityCriteriaAttachmentRow[]> {
    const calls: Observable<unknown>[] = [
      ...removedDocumentIds.map((id) => this.deleteAttachment(id)),
      ...rows
        .filter((row) => !row.documentId && (row.file || row.description.trim()))
        .map((row) => this.uploadAttachment(criteriaSetId, row)),
    ];
    if (!calls.length) {
      return of(rows);
    }
    return forkJoin(calls).pipe(switchMap(() => this.attachments(criteriaSetId)));
  }

  private uploadAttachment(criteriaSetId: number, row: QualityCriteriaAttachmentRow): Observable<unknown> {
    const description = row.description.trim();
    const formData = new FormData();
    // Phần `document` là JSON nên phải là Blob có content-type, không phải string thuần —
    // @RequestPart("document") của Spring cần Content-Type để bind sang DocumentReq.
    formData.append(
      'document',
      new Blob(
        [
          JSON.stringify({
            // `documentName` là @NotBlank phía backend — dòng chỉ có tệp thì lấy tên tệp làm tên.
            documentName: description || row.fileName || 'Tài liệu đính kèm',
            documentType: QUALITY_CRITERIA_OBJECT_TYPE,
            description: description || null,
            status: 1,
          }),
        ],
        { type: 'application/json' },
      ),
    );
    if (row.file) {
      formData.append('files', row.file, row.file.name);
    }
    return this.http
      .post<DocumentApiRow, FormData>(null, formData, apiDtnn.qualityDocument.upload, {
        ...this.ctx(QUALITY_CRITERIA_REQUEST_ID.UPLOAD_ATTACHMENT),
      })
      .pipe(
        switchMap((doc) =>
          this.http.post<void, { objectType: string; objectId: number; linkRole: string }>(
            null,
            {
              objectType: QUALITY_CRITERIA_OBJECT_TYPE,
              objectId: criteriaSetId,
              linkRole: ATTACHMENT_LINK_ROLE,
            },
            apiDtnn.qualityDocument.link,
            { ...this.ctx(QUALITY_CRITERIA_REQUEST_ID.UPLOAD_ATTACHMENT), id: doc?.documentId },
          ),
        ),
      );
  }

  private deleteAttachment(documentId: number): Observable<unknown> {
    return this.http.delete<void>(null, apiDtnn.qualityDocument.delete, {
      ...this.ctx(QUALITY_CRITERIA_REQUEST_ID.DELETE_ATTACHMENT),
      id: documentId,
    });
  }

}
