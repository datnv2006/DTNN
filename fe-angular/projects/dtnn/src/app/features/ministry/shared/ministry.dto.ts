/**
 * Mô hình CHUNG của 2 màn Nhập / Xuất hàng từ các Bộ/Ngành (md `Bo_nganh/1-…` và `2-…` mô tả
 * giống hệt nhau, chỉ khác nhãn Ngày nhập↔Ngày xuất, Loại nhập↔Loại xuất).
 *
 * Tên trường BE khác nhau giữa 2 service (`importDate` ↔ `movementDate`, `note` ↔ `description`…)
 * nên mỗi service tự đổi ở biên vào/ra; từ facade trở lên chỉ còn các kiểu dưới đây.
 */

/** Một tệp đính kèm của bản ghi (BE trả khi xem/sửa). */
export interface MinistryAttachment {
  documentId: number;
  fileId: number | null;
  fileName: string;
  fileSize: number | null;
  /** Cột "Nội dung" của bảng File đính kèm (`DOCUMENT.DESCRIPTION`, ≤500). */
  content: string | null;
}

export interface MinistryRecord {
  id: number;
  ministryCode: string;
  /** `Mã — Tên`. */
  ministryLabel: string;
  /** `yyyy-MM-dd` — ngày nhập / ngày xuất. */
  date: string;
  method: string;
  methodLabel: string;
  goodsCategoryId: number | null;
  categoryLabel: string;
  goodsId: number;
  goodsLabel: string;
  uom: string;
  qty: number;
  unitPrice: number;
  amount: number;
  warehouseId: number;
  warehouseLabel: string;
  note: string | null;
  files: MinistryAttachment[];
  /** Quá hạn M ngày kể từ ngày tạo: ẩn Sửa/Xóa. */
  locked: boolean;
  createdAt: string | null;
  createdBy: string | null;
  updatedAt: string | null;
  updatedBy: string | null;
}

/** Điều kiện lọc — `null` = Tất cả. Ngày dạng `yyyy-MM-dd`. */
export interface MinistryFilter {
  keyword: string;
  ministryCode: string | null;
  method: string | null;
  goodsCategoryId: number | null;
  goodsId: number | null;
  warehouseId: number | null;
  dateFrom: string | null;
  dateTo: string | null;
}

/** Một dòng bảng File đính kèm khi Lưu. */
export interface MinistryFileRef {
  documentId: number;
  content: string | null;
}

export interface MinistryRequest {
  ministryCode: string;
  date: string;
  method: string;
  goodsCategoryId: number;
  goodsId: number;
  qty: number;
  unitPrice: number;
  warehouseId: number;
  note: string | null;
  files: MinistryFileRef[];
}

export interface MinistryPage {
  content: MinistryRecord[];
  totalElements: number;
}

/** Kết quả "Nhập từ file". `fileName` / `fileBase64` chỉ có khi có dòng lỗi. */
export interface MinistryImportOutcome {
  total: number;
  success: number;
  failed: number;
  fileName: string | null;
  fileBase64: string | null;
}

export type MinistryFormMode = 'create' | 'edit' | 'view';

export type MinistryFormResult = { savedMode: 'create' | 'edit' } | null;
