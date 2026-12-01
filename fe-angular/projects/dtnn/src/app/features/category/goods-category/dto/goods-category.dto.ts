export interface AttachmentDto {
  linkId?: number;
  documentId?: number;
  fileId?: number;
  fileName?: string;
  fileUrl?: string;
  fileSize?: number;
  contentType?: string;
  content?: string;
  name?: string;
  url?: string;
  size?: number;
  key?: string;
}

export interface GoodsCategoryDto {
  id?: number;
  /** Nhập tay khi tạo mới (md 21/10, ≤ 50 ký tự, không trùng kể cả bản ghi Hết hiệu lực), bất biến khi sửa. */
  categoryCode: string;
  categoryName?: string;
  goodsClassName?: string;
  ministryCode?: string;
  ministryCodes?: string[];
  ministryName?: string;
  /** Mã `AP_DOMAIN` TYPE=`PURPOSE`: BAO_QUAN / DU_TRU / KHAC. */
  purpose?: string | null;
  /** Bắt buộc, ≤ 100 ký tự CHỈ khi `purpose = 'KHAC'`; ngược lại để null. */
  purposeOther?: string | null;
  description?: string;
  status?: number;
  attachments?: AttachmentDto[];
  createdAt?: string;
  createdBy?: string;
  updatedAt?: string;
  updatedBy?: string;
}

/** Body tạo/sửa: `categoryCode` bắt buộc khi tạo; khi sửa backend bỏ qua (mã bất biến). */
export type GoodsCategorySaveRequest = Omit<GoodsCategoryDto, 'categoryCode'> & { categoryCode?: string | null };

export interface GoodsCategorySearchParams {
  keyword?: string;
  categoryCode?: string;
  categoryName?: string;
  goodsClassName?: string;
  ministryCode?: string;
  purpose?: string;
  status?: number;
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface GoodsCategoryPageResponse {
  content: GoodsCategoryDto[];
  totalElements: number;
}

export type GoodsCategoryDialogMode = 'create' | 'edit' | 'view' | 'copy';

export interface GoodsCategoryImportResultDto {
  totalRows: number;
  successCount: number;
  errorCount: number;
  fileContent?: string;
  fileName?: string;
  errorDetails?: string[];
  successList?: GoodsCategoryDto[];
}
