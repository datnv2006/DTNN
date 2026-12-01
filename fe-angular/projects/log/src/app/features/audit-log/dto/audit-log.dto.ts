/** Một dòng danh sách — map từ `AuditLogRes` của library/fis-audit (Mongo `table_log`). */
export interface AuditLog {
  id: string;
  moduleLogId: string;
  tableName: string;
  rowId: string;
  actionType: string;
  userId: string;
  actionDate: string;
  /** Mã app ghi vết (`AUDIT_CLIENT_APP.APP_CODE`); bản ghi cũ chưa gắn app thì null. */
  appCode: string | null;
}

/** Diff một cột. Backend: `ColumnDiffRes` (Mongo `column_log`). */
export interface ColumnDiff {
  columnName: string;
  oldValue: string | null;
  newValue: string | null;
}

/** Chi tiết — backend `AuditDetailRes`. */
export interface AuditLogDetail {
  tableLogId: string;
  moduleLogId: string;
  tableName: string;
  rowId: string;
  actionType: string;
  userId: string;
  actionDate: string;
  appCode: string | null;
  columns: ColumnDiff[];
}

/** Điều kiện lọc trên màn — khớp `AuditLogFilterRequest` của backend. */
export interface AuditLogSearchCriteria {
  tableName?: string;
  action?: string;
  userId?: string;
  rowId?: string;
  /** Khớp CHÍNH XÁC mã app; rỗng = tất cả. */
  appCode?: string;
  fromDate?: string;
  toDate?: string;
}

export interface AuditLogSearchParams extends AuditLogSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface AuditLogPageResponse {
  content: AuditLog[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
  numberOfElements: number;
}
