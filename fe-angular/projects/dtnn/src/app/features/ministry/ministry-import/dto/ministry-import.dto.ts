import type { BackendFile } from '../../shared/ministry-mapping';
import type { MinistryFileRef } from '../../shared/ministry.dto';

/** Mirror `MinistryImportDto` của inventory-service. */
export interface MinistryImportDto {
  id: number;
  ministryCode: string;
  ministryName: string | null;
  importDate: string;
  method: string;
  methodName: string | null;
  goodsCategoryId: number | null;
  goodsCategoryCode: string | null;
  goodsCategoryName: string | null;
  goodsId: number;
  goodsCode: string | null;
  goodsName: string | null;
  uom: string | null;
  qty: number;
  unitPrice: number;
  amount: number;
  warehouseId: number;
  warehouseCode: string | null;
  warehouseName: string | null;
  note: string | null;
  createdAt: string | null;
  createdBy: string | null;
  updatedAt: string | null;
  updatedBy: string | null;
  locked: boolean;
  files: BackendFile[] | null;
}

/** Mirror `MinistryImportFilterRequest`. */
export interface MinistryImportFilterBody {
  keyword: string | null;
  ministryCode: string | null;
  goodsCategoryId: number | null;
  goodsId: number | null;
  warehouseId: number | null;
  method: string | null;
  importDateFrom: string | null;
  importDateTo: string | null;
}

/** Mirror `MinistryImportRequest`: `files` thay cho `documentIds`. */
export interface MinistryImportRequestBody {
  ministryCode: string;
  importDate: string;
  method: string;
  goodsCategoryId: number;
  goodsId: number;
  qty: number;
  unitPrice: number;
  warehouseId: number;
  note: string | null;
  files: MinistryFileRef[];
}

export interface MinistryImportPageBody {
  content: MinistryImportDto[];
  totalElements: number;
}

/** Mirror `MinistryImportResultDto`; `fileName` = `bn-nhap-hang_ket-qua-nhap.xlsx`. */
export interface MinistryImportResultBody {
  total: number;
  imported: number;
  failed: number;
  fileName: string | null;
  errorFileBase64: string | null;
}
