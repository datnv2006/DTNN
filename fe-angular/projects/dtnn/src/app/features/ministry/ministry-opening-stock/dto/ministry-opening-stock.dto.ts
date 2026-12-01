/** Tồn kho ban đầu của Bộ/Ngành — khớp `OpeningStockDto` của inventory-service (request lẫn response). */
export interface OpeningStockDto {
  id?: number | null;
  /** Bộ/Ngành = nút gốc cây kho. Gửi kèm khi Thêm/Sửa để BE kiểm Kho / Danh mục hàng thuộc đúng Bộ. */
  ministryId?: number | null;
  ministryCode?: string | null;
  ministryName?: string | null;
  /** `yyyy-MM-dd`, trong khoảng [hôm nay − N, hôm nay]. */
  openingDate?: string | null;
  goodsCategoryId?: number | null;
  goodsCategoryCode?: string | null;
  goodsCategoryName?: string | null;
  goodsId?: number | null;
  goodsCode?: string | null;
  goodsName?: string | null;
  uom?: string | null;
  /** Tên ĐVT do BE tra từ AP_DOMAIN UNIT. */
  uomName?: string | null;
  qty?: number | null;
  unitPrice?: number | null;
  /** CHỈ ĐỌC: qty × unitPrice do BE tính. */
  totalValue?: number | null;
  warehouseId?: number | null;
  warehouseCode?: string | null;
  warehouseName?: string | null;
  note?: string | null;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
  /** `false` khi đã quá M ngày kể từ ngày tạo — ẩn Sửa/Xóa, chỉ còn Xem. */
  editable?: boolean | null;
  /** CHỈ ĐỂ HIỂN THỊ ở lưới (FE ghép `Mã — Tên`), không gửi BE. */
  ministryLabel?: string;
  goodsCategoryLabel?: string;
  goodsLabel?: string;
  warehouseLabel?: string;
  uomLabel?: string;
}

/** Bộ lọc của `OpeningStockFilterRequest` (field suy từ `OpeningStockServiceImpl.buildSpecification`). */
export interface OpeningStockFilter {
  keyword: string;
  ministryId: number | null;
  warehouseId: number | null;
  goodsCategoryId: number | null;
  goodsId: number | null;
  /** `yyyy-MM-dd`. */
  openingDateFrom: string;
  openingDateTo: string;
}

export interface OpeningStockPageResponse {
  content: OpeningStockDto[];
  totalElements: number;
  totalPages: number;
  pageSize: number;
}

/** `GET /opening-stock/params`: N = khoảng Thời điểm chốt (ngày), M = hạn khóa Sửa/Xóa (ngày). */
export interface OpeningStockParams {
  dateRangeDays: number;
  lockDays: number;
}

/** Kết quả "Nhập từ file". Có dòng lỗi thì kèm file kết quả (base64) để FE tự tải về. */
export interface OpeningStockImportResult {
  total: number;
  imported: number;
  skipped: number;
  errors?: string[] | null;
  message?: string | null;
  resultFileName?: string | null;
  resultFileBase64?: string | null;
}

/** Một dòng bảng File đính kèm (Nội dung + Tên file). */
export interface OpeningStockAttachmentRow {
  /** Khóa tạm phía FE để `@for` theo dõi dòng trước khi có `documentId`. */
  key: string;
  documentId?: number | null;
  fileId?: number | null;
  description: string;
  fileName: string;
  /** Tệp mới chọn, chưa upload. */
  file?: File | null;
}

export interface OpeningStockOption<T = number> {
  value: T;
  label: string;
  /** Mã nút — dùng làm `ministryCode` khi tra Danh mục hàng của Bộ. */
  code?: string;
  /** Đơn vị tính (chỉ có ở lựa chọn Tên hàng) — form tự điền khi chọn hàng. */
  uom?: string;
  /** Tên ĐVT (BE tra sẵn). */
  uomName?: string;
}

export type OpeningStockDialogMode = 'add' | 'edit' | 'view';

export interface OpeningStockFormDialogData {
  mode: OpeningStockDialogMode;
  /** Dòng cần Sửa/Xem; Thêm mới thì bỏ trống. */
  record?: OpeningStockDto;
  /** Các `OpeningStockOption` Bộ/Ngành đã nạp ở màn danh sách. */
  ministryOptions: OpeningStockOption[];
  /** Thêm mới chọn sẵn Bộ đang lọc ở danh sách. */
  defaultMinistryId?: number | null;
  params: OpeningStockParams;
}

/** Node cây kho của `GET /category/api/warehouse/tree`. Nút gốc (`parentId` null) = Bộ/Ngành. */
export interface OpeningStockWarehouseNode {
  id: number;
  code: string;
  name: string;
  parentId: number | null;
  /** Cấp của nút; nút gốc Bộ/Ngành không có cấp (`WH_LEVEL` NULL). */
  whLevel?: string | null;
  children?: OpeningStockWarehouseNode[];
}

/** Bản ghi thô của `DocumentController` (inventory-service). */
export interface OpeningStockDocumentRow {
  documentId?: number;
  documentName?: string | null;
  description?: string | null;
  files?: { fileId?: number; fileName?: string | null }[];
}

/** Đóng popup Thêm/Sửa kèm kết quả. */
export interface OpeningStockSaveResult extends OpeningStockDto {
  isEdit: boolean;
}
