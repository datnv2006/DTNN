import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable, concat, forkJoin, map, of, switchMap, toArray } from 'rxjs';
import type { QualityPageResponse, QualitySubmitRequest } from '../../shared/dto/quality-common.dto';
import {
  MAINTENANCE_APPROVAL_ROLE,
  MAINTENANCE_ATTACHMENT_ROLE,
  MAINTENANCE_OBJECT_TYPE,
  MAINTENANCE_REQUEST_ID,
} from '../constants/maintenance.const';
import type {
  WarrantyStockInfo,
  MaintenanceRecord,
  MaintenanceRequest,
  MaintenanceSearchCriteria,
  MaintenanceSearchParams,
  WarrantyAttachmentRow,
  WarrantyContractOption,
  WarrantyLookupStatistics,
} from '../dto/maintenance.dto';

/** Bản ghi `GET /documents/by-object` — chỉ các trường Khung 3 dùng. */
interface DocumentApiRow {
  documentId?: number;
  documentName?: string | null;
  issueBy?: string | null;
  description?: string | null;
  files?: { fileId?: number; fileName?: string | null }[];
}

/**
 * Loại hàng / Tên hàng của dòng đính kèm: bảng DOCUMENT không có cột hàng hóa nên cất dạng JSON
 * trong `DESCRIPTION` (đọc hỏng / dữ liệu cũ thì bỏ qua, không làm vỡ cả khung).
 */
const parseGoods = (description?: string | null): { goodsCategoryId: number | null; goodsId: number | null } => {
  try {
    const value = JSON.parse(description ?? '') as { goodsCategoryId?: number; goodsId?: number };
    return { goodsCategoryId: value?.goodsCategoryId ?? null, goodsId: value?.goodsId ?? null };
  } catch {
    return { goodsCategoryId: null, goodsId: null };
  }
};

const toAttachmentRow = (row: DocumentApiRow, index: number): WarrantyAttachmentRow => {
  const file = (row.files ?? [])[0];
  return {
    key: `ATT-${row.documentId ?? index}`,
    documentId: row.documentId ?? null,
    fileId: file?.fileId ?? null,
    ...parseGoods(row.description),
    issuer: row.issueBy ?? null,
    fileName: file?.fileName ?? row.documentName ?? '',
    file: null,
  };
};

const normalizeText = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : undefined;
};

/** Field backend tự suy ra hoặc chỉ đổi qua API riêng — gửi lên chỉ gây nhiễu, bỏ trước khi gửi. */
const READ_ONLY_FIELDS = new Set<string>([
  'docTypeCode',
  'goodsCategoryName',
  'goodsName',
  'goodsCode',
  'siteId',
  'siteName',
  'buildingId',
  'warehouseName',
  'branchName',
  'binName',
  'keeper',
  'serviceCount',
  'warrantyState',
  'approvalStatus',
  'approvedDate',
  'createdBy',
  'createdAt',
  'updatedBy',
  'updatedAt',
]);

const toPayload = (data: MaintenanceRequest): Record<string, unknown> => {
  const payload = Object.fromEntries(Object.entries(data).filter(([key]) => !READ_ONLY_FIELDS.has(key)));
  return {
    ...payload,
    docNo: normalizeText(data.docNo) ?? null,
    dispatchNo: normalizeText(data.dispatchNo) ?? null,
    equipmentCode: normalizeText(data.equipmentCode) ?? null,
    serialNo: normalizeText(data.serialNo) ?? null,
    partnerOrg: normalizeText(data.partnerOrg) ?? null,
    managingOrg: normalizeText(data.managingOrg) ?? null,
    providerOrg: normalizeText(data.providerOrg) ?? null,
    providerAddress: normalizeText(data.providerAddress) ?? null,
  };
};

/** Phần `filter` dùng chung cho tìm kiếm và xuất danh sách — hai API phải lọc giống hệt nhau. */
const toFilter = (params: MaintenanceSearchCriteria) => ({
  keyword: normalizeText(params.keyword),
  serviceType: params.serviceType ?? null,
  siteId: params.siteId ?? null,
  goodsCategoryId: params.goodsCategoryId ?? null,
  warrantyState: params.warrantyState ?? null,
  approvalStatus: params.approvalStatus ?? null,
  fromDate: params.fromDate ?? null,
  toDate: params.toDate ?? null,
  equipmentCode: normalizeText(params.equipmentCode),
  equipmentName: normalizeText(params.equipmentName),
  equipmentTypeId: params.equipmentTypeId ?? null,
  buildingId: params.buildingId ?? null,
  warehouseId: params.warehouseId ?? null,
  partnerOrg: normalizeText(params.partnerOrg),
  serialNo: normalizeText(params.serialNo),
  warrantyType: params.warrantyType ?? null,
  importDateFrom: params.importDateFrom ?? null,
  importDateTo: params.importDateTo ?? null,
  warrantyStartDateFrom: params.warrantyStartDateFrom ?? null,
  warrantyStartDateTo: params.warrantyStartDateTo ?? null,
  warrantyEndDateFrom: params.warrantyEndDateFrom ?? null,
  warrantyEndDateTo: params.warrantyEndDateTo ?? null,
});

/**
 * API hồ sơ bảo hành / phiếu bảo dưỡng (`/inventory/api/equipment-maintenance/*`).
 *
 * `serviceType` luôn do facade ép vào filter theo tab đang mở; service không tự đoán.
 */
@Injectable()
export class MaintenanceService {
  private readonly http = inject(AppHttpApiService);

  private ctx(requestId: string) {
    return { context: new HttpContext().set(HttpApiService.REQUEST_ID, requestId) };
  }

  search(params: MaintenanceSearchParams): Observable<QualityPageResponse<MaintenanceRecord>> {
    const body = {
      filter: toFilter(params),
      pagination: { page: params.page, size: params.pageSize },
      // Chỉ gửi cột người dùng chọn — backend tự nối khóa chính làm sort phá hòa.
      sorts: [
        { field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() },
      ],
    };
    return this.http
      .post<QualityPageResponse<MaintenanceRecord>, typeof body>(
        null,
        body,
        apiDtnn.equipmentMaintenance.search,
        this.ctx(MAINTENANCE_REQUEST_ID.SEARCH),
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

  getById(id: number): Observable<MaintenanceRecord> {
    return this.http.get<MaintenanceRecord>(null, apiDtnn.equipmentMaintenance.byId, {
      ...this.ctx(MAINTENANCE_REQUEST_ID.BY_ID),
      id,
    });
  }

  create(data: MaintenanceRequest): Observable<MaintenanceRecord> {
    return this.http.post<MaintenanceRecord, Record<string, unknown>>(
      null,
      toPayload(data),
      apiDtnn.equipmentMaintenance.create,
      this.ctx(MAINTENANCE_REQUEST_ID.CREATE),
    );
  }

  update(data: MaintenanceRequest): Observable<MaintenanceRecord> {
    return this.http.put<MaintenanceRecord, Record<string, unknown>>(
      null,
      toPayload(data),
      apiDtnn.equipmentMaintenance.update,
      this.ctx(MAINTENANCE_REQUEST_ID.UPDATE),
    );
  }

  /** Có `id` thì cập nhật, không thì tạo mới. */
  save(data: MaintenanceRequest): Observable<MaintenanceRecord> {
    return data.id ? this.update(data) : this.create(data);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.equipmentMaintenance.delete, {
      ...this.ctx(MAINTENANCE_REQUEST_ID.DELETE),
      id,
    });
  }

  /** Lịch sử bảo hành/sửa chữa của một thiết bị (cùng số serial). */
  serviceLogs(id: number): Observable<MaintenanceRecord[]> {
    return this.http
      .get<MaintenanceRecord[]>(null, apiDtnn.equipmentMaintenance.serviceLogs, {
        ...this.ctx(MAINTENANCE_REQUEST_ID.SERVICE_LOGS),
        id,
      })
      .pipe(map((rows) => rows ?? []));
  }

  /** Nhật ký bảo hành — các hồ sơ bảo hành cùng loại vật tư thiết bị. */
  warrantyLogs(goodsCategoryId: number, excludeId?: number | null): Observable<MaintenanceRecord[]> {
    const excludeParam = excludeId ? `&excludeId=${excludeId}` : '';
    const query = `goodsCategoryId=${goodsCategoryId}${excludeParam}`;
    return this.http
      .get<MaintenanceRecord[]>(
        null,
        `${apiDtnn.equipmentMaintenance.warrantyLogs}?${query}`,
        this.ctx(MAINTENANCE_REQUEST_ID.WARRANTY_LOGS),
      )
      .pipe(map((rows) => rows ?? []));
  }

  /**
   * Hợp đồng cho ô "Số hợp đồng" tab Bảo hành — mỗi dòng hàng một bản ghi. Nguồn SYNC_CONTRACT (đồng
   * bộ từ hệ thống ngoài, DEV đang 0 dòng) nên lỗi hay rỗng đều trả mảng rỗng, không chặn form.
   */
  warrantyContracts(keyword?: string | null): Observable<WarrantyContractOption[]> {
    const cleaned = normalizeText(keyword);
    const query = cleaned ? `?keyword=${encodeURIComponent(cleaned)}` : '';
    return this.http
      .get<WarrantyContractOption[]>(
        null,
        `${apiDtnn.equipmentMaintenance.warrantyContracts}${query}`,
        this.ctx(MAINTENANCE_REQUEST_ID.WARRANTY_CONTRACTS),
      )
      .pipe(map((rows) => rows ?? []));
  }

  /**
   * Thời hạn BH + Ngày bắt đầu BH tự điền ở tab Bảo hành (bao-hanh-vt-tb.md dòng 86-87; anh Hà 23/10: đọc tồn kho chi
   * tiết theo vị trí kho + hàng, ưu tiên đúng Số serial). Không có dữ liệu hay lỗi → `null`, form để trống.
   */
  warrantyStock(warehouseId: number | null, goodsId: number, serialNo?: string | null): Observable<WarrantyStockInfo | null> {
    const params = new URLSearchParams({ goodsId: `${goodsId}` });
    // Vị trí chỉ để ưu tiên dòng tồn đúng chỗ — tra theo Tên hàng kể cả khi chưa chọn (bao-hanh-vt-tb.md 23/10).
    if (warehouseId != null) {
      params.set('warehouseId', `${warehouseId}`);
    }
    const serial = normalizeText(serialNo);
    if (serial) {
      params.set('serialNo', serial);
    }
    return this.http
      .get<WarrantyStockInfo | null>(
        null,
        `${apiDtnn.equipmentMaintenance.warrantyStock}?${params.toString()}`,
        this.ctx(MAINTENANCE_REQUEST_ID.WARRANTY_STOCK),
      )
      .pipe(map((info) => info ?? null));
  }

  // ----- Khung 3: File tài liệu đính kèm (DOCUMENT / DOCUMENT_FILE / DOCUMENT_LINK sẵn có) --------

  /** Các dòng đính kèm đã lưu của một hồ sơ. */
  attachments(id: number): Observable<WarrantyAttachmentRow[]> {
    return this.http
      .get<DocumentApiRow[]>(null, apiDtnn.qualityDocument.byObject, {
        ...this.ctx(MAINTENANCE_REQUEST_ID.ATTACHMENTS),
        objectType: MAINTENANCE_OBJECT_TYPE,
        objectId: id,
        role: MAINTENANCE_ATTACHMENT_ROLE,
      })
      .pipe(
        map((rows) =>
          (rows ?? [])
            .map(toAttachmentRow)
            // API không bảo đảm thứ tự; documentId tăng dần = thứ tự người dùng đã thêm dòng.
            .sort((a, b) => (a.documentId ?? 0) - (b.documentId ?? 0)),
        ),
      );
  }

  /**
   * Đồng bộ Khung 3 SAU khi hồ sơ đã có id: dòng mới có tệp thì upload + link, dòng bị bỏ thì xóa
   * document. Không có API sửa document nên dòng đã lưu chỉ xóa được, không sửa.
   */
  syncAttachments(id: number, rows: WarrantyAttachmentRow[], removedDocumentIds: number[]): Observable<unknown> {
    const removals = removedDocumentIds.map((documentId) =>
      this.http.delete<void>(null, apiDtnn.qualityDocument.delete, {
        ...this.ctx(MAINTENANCE_REQUEST_ID.DELETE_ATTACHMENT),
        id: documentId,
      }),
    );
    // Upload LẦN LƯỢT để documentId tăng theo đúng thứ tự dòng trên bảng (chạy song song thì đảo thứ tự).
    const uploads = rows.filter((row) => !row.documentId && row.file).map((row) => this.uploadAttachment(id, row));
    return concat(removals.length ? forkJoin(removals) : of([]), ...uploads).pipe(toArray());
  }

  private uploadAttachment(id: number, row: WarrantyAttachmentRow): Observable<unknown> {
    return this.uploadDocument(
      id,
      row.file as File,
      {
        documentType: MAINTENANCE_OBJECT_TYPE,
        issueBy: row.issuer,
        description: JSON.stringify({ goodsCategoryId: row.goodsCategoryId, goodsId: row.goodsId }),
      },
      MAINTENANCE_ATTACHMENT_ROLE,
      MAINTENANCE_REQUEST_ID.UPLOAD_ATTACHMENT,
    );
  }

  /**
   * Văn bản phê duyệt BÊN NGOÀI (popup Hình thức gửi duyệt → Tải lên): upload rồi gắn vào hồ sơ với vai trò `SIGNED_DOC`.
   * Chạy TRƯỚC khi gọi {@link submit} — lỗi tải tệp thì hồ sơ chưa đổi trạng thái.
   */
  uploadApprovalDocument(id: number, file: File): Observable<unknown> {
    return this.uploadDocument(
      id,
      file,
      { documentType: 'EXTERNAL_APPROVAL' },
      MAINTENANCE_APPROVAL_ROLE,
      MAINTENANCE_REQUEST_ID.UPLOAD_APPROVAL,
    );
  }

  /** Upload 1 tệp thành DOCUMENT rồi gắn vào hồ sơ qua DOCUMENT_LINK với `linkRole`. */
  private uploadDocument(
    id: number,
    file: File,
    fields: Record<string, unknown>,
    linkRole: string,
    requestId: string,
  ): Observable<unknown> {
    const formData = new FormData();
    // Phần `document` là JSON nên phải là Blob có content-type — @RequestPart cần Content-Type để bind.
    formData.append(
      'document',
      new Blob([JSON.stringify({ documentName: file.name, ...fields, status: 1 })], { type: 'application/json' }),
    );
    formData.append('files', file, file.name);
    return this.http
      .post<DocumentApiRow, FormData>(null, formData, apiDtnn.qualityDocument.upload, {
        ...this.ctx(requestId),
      })
      .pipe(
        switchMap((doc) =>
          this.http.post<void, { objectType: string; objectId: number; linkRole: string }>(
            null,
            { objectType: MAINTENANCE_OBJECT_TYPE, objectId: id, linkRole },
            apiDtnn.qualityDocument.link,
            { ...this.ctx(requestId), id: doc?.documentId },
          ),
        ),
      );
  }

  submit(id: number, data?: QualitySubmitRequest | null): Observable<MaintenanceRecord> {
    const body = {
      signSubmitMode: data?.signSubmitMode ?? 'INTERNAL',
      extApprovalNo: normalizeText(data?.extApprovalNo) ?? null,
      extApprovalDate: data?.extApprovalDate ?? null,
    };
    return this.http.put<MaintenanceRecord, typeof body>(null, body, apiDtnn.equipmentMaintenance.submit, {
      ...this.ctx(MAINTENANCE_REQUEST_ID.SUBMIT),
      id,
    });
  }

  approve(id: number): Observable<MaintenanceRecord> {
    return this.http.put<MaintenanceRecord, Record<string, never>>(null, {}, apiDtnn.equipmentMaintenance.approve, {
      ...this.ctx(MAINTENANCE_REQUEST_ID.APPROVE),
      id,
    });
  }

  reject(id: number, reason: string): Observable<MaintenanceRecord> {
    const body = { reason: reason.trim() };
    return this.http.put<MaintenanceRecord, typeof body>(null, body, apiDtnn.equipmentMaintenance.reject, {
      ...this.ctx(MAINTENANCE_REQUEST_ID.REJECT),
      id,
    });
  }

  /**
   * "Xuất danh sách" tab Bảo hành theo bộ lọc hiện tại.
   *
   * KHÔNG gửi phân trang: backend xuất trọn kết quả lọc (cùng cách màn Chỉ tiêu chất lượng).
   */
  exportList(criteria: MaintenanceSearchCriteria): Observable<Blob> {
    const body = { filter: toFilter(criteria) };
    return this.http.post<Blob, typeof body>(null, body, apiDtnn.equipmentMaintenance.export, {
      ...this.ctx(MAINTENANCE_REQUEST_ID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }

  /**
   * "Xuất danh sách" tab Bảo dưỡng VTTB (7 cột chuẩn theo đặc tả bao-duong-vt-tb.md).
   */
  exportMaintenanceList(criteria: MaintenanceSearchCriteria): Observable<Blob> {
    const body = { filter: toFilter(criteria) };
    return this.http.post<Blob, typeof body>(null, body, apiDtnn.equipmentMaintenance.exportMaintenance, {
      ...this.ctx(MAINTENANCE_REQUEST_ID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }

  /**
   * "Xuất Excel" tab Tra cứu thông tin BH (17 cột theo đặc tả 1-Tra-cuu-thong-tin-bh.md).
   */
  exportWarrantyLookup(criteria: MaintenanceSearchCriteria): Observable<Blob> {
    const body = { filter: toFilter(criteria) };
    return this.http.post<Blob, typeof body>(null, body, apiDtnn.equipmentMaintenance.exportWarrantyLookup, {
      ...this.ctx(MAINTENANCE_REQUEST_ID.EXPORT),
      responseType: 'blob' as 'json',
    });
  }

  /** Thủ kho của Kho — cây kho không trả `keeper` nên phải đọc chi tiết node. */
  warehouseKeeper(warehouseId: number): Observable<string | null> {
    return this.http
      .get<{ keeper?: string | null }>(null, apiDtnn.warehouse.detail, {
        ...this.ctx(MAINTENANCE_REQUEST_ID.WAREHOUSE_DETAIL),
        id: warehouseId,
      })
      .pipe(map((node) => node?.keeper ?? null));
  }

  /** Lấy 5 chỉ số thống kê bảo hành (thẻ KPI) cho tab Tra cứu thông tin BH. */
  getWarrantyStatistics(): Observable<WarrantyLookupStatistics> {
    return this.http.get<WarrantyLookupStatistics>(
      null,
      apiDtnn.equipmentMaintenance.warrantyStatistics,
      this.ctx(MAINTENANCE_REQUEST_ID.WARRANTY_STATISTICS),
    );
  }

  /** Đếm số lượng theo từng tab trạng thái bảo hành trên tập đã lọc. */
  countWarrantyTabs(criteria: MaintenanceSearchCriteria): Observable<WarrantyLookupStatistics> {
    const body = { filter: toFilter(criteria) };
    return this.http.post<WarrantyLookupStatistics, typeof body>(
      null,
      body,
      apiDtnn.equipmentMaintenance.warrantyTabCounts,
      this.ctx(MAINTENANCE_REQUEST_ID.WARRANTY_TAB_COUNTS),
    );
  }

  /** Danh sách nhà cung cấp / đơn vị bảo hành distinct dùng cho combobox lọc. */
  getDistinctProviders(serviceType: string = 'WARRANTY'): Observable<string[]> {
    return this.http.get<string[]>(
      null,
      apiDtnn.equipmentMaintenance.distinctProviders,
      {
        ...this.ctx(MAINTENANCE_REQUEST_ID.DISTINCT_PROVIDERS),
        serviceType,
      },
    );
  }
}
