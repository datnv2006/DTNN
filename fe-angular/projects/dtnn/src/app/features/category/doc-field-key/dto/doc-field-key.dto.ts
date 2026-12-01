/**
 * Khớp `DocFieldKeyDto.java` (backend/category-service) — Từ điển trường toàn hệ thống,
 * bảng DOC_FIELD_KEY.
 */
export interface DocFieldKeyDto {
  docFieldKeyId?: number;
  fieldKey: string;
  labelVi: string;
  dataType: string;
  storage: string;
  linkType?: string | null;
  isLocked?: number;
  sourceKind?: string | null;
  sourceRef?: string | null;
  showInList?: number;
  clickAction?: string | null;
  clickTarget?: string | null;
  description?: string | null;
  status?: number;
  usedCount?: number;
  createdAt?: string;
  createdBy?: string;
  updatedAt?: string;
  updatedBy?: string;
}

export interface DocFieldKeySearchCriteria {
  keyword?: string | null;
  dataType?: string | null;
  status?: number | null;
}

export interface DocFieldKeySearchParams extends DocFieldKeySearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface DocFieldKeyPageResponse {
  content: DocFieldKeyDto[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
}

/** Chân bảng danh sách — "Tổng N khoá"; IS_LOCKED đã được bỏ khỏi schema. */
export interface DocFieldKeySummary {
  totalCount: number;
}

/** Một dòng của popup "Dùng ở" — khớp `DocFieldKeyUsageRes.java`. */
export interface DocFieldKeyUsage {
  docTypeId: number;
  docTypeCode?: string;
  docTypeName?: string;
  inHeader: boolean;
  gridKeys?: string[];
}

export type DocFieldKeyDialogMode = 'add' | 'edit' | 'view';

export interface DocFieldKeyFormDialogData {
  mode: DocFieldKeyDialogMode;
  editData?: DocFieldKeyDto;
  linkTypeOptions?: { label: string; value: string }[];
}
