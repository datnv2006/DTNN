import type { BackendFile } from '../../shared/ministry-mapping';
import type { MinistryFileRef } from '../../shared/ministry.dto';

/** Mirror `MinistryExportDto` của inventory-service (nhãn danh mục dạng `Mã — Tên`). */
export interface MinistryExportDto {
  movementId: number;
  ministryCode: string;
  ministryName: string | null;
  movementDate: string;
  method: string;
  methodName: string | null;
  goodsCategoryId: number | null;
  goodsCategoryLabel: string | null;
  goodsId: number;
  goodsLabel: string | null;
  uom: string | null;
  qty: number;
  unitPrice: number;
  amount: number;
  warehouseId: number;
  warehouseLabel: string | null;
  description: string | null;
  /** Hợp đồng mới: kèm cột Nội dung (`content`) của bảng File đính kèm. */
  files: BackendFile[] | null;
  /** Quá M ngày kể từ ngày tạo: khóa Sửa/Xóa. */
  locked: boolean;
  createdAt: string | null;
  createdBy: string | null;
  updatedAt: string | null;
  updatedBy: string | null;
}

/** Mirror `MinistryExportReq`: `files` thay cho `documentIds`. */
export interface MinistryExportRequestBody {
  ministryCode: string;
  movementDate: string;
  method: string;
  goodsCategoryId: number;
  goodsId: number;
  warehouseId: number;
  qty: number;
  unitPrice: number;
  description: string | null;
  files: MinistryFileRef[];
}

/** Mirror `MinistryExportFilterRequest`. */
export interface MinistryExportFilterBody {
  keyword: string | null;
  ministryCode: string | null;
  goodsCategoryId: number | null;
  goodsId: number | null;
  warehouseId: number | null;
  method: string | null;
  dateFrom: string | null;
  dateTo: string | null;
}

export interface MinistryExportPageBody {
  content: MinistryExportDto[];
  totalElements: number;
}

/** Mirror `MinistryExportImportResultDto`; `fileName` mới, `resultFileName` cũ còn được nhận. */
export interface MinistryExportImportResultBody {
  total: number;
  success: number;
  failed: number;
  fileName?: string | null;
  resultFileName?: string | null;
  resultFileBase64: string | null;
}
