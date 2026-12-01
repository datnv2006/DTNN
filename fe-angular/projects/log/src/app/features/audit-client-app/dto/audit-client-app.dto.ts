/** Khớp `AuditClientAppDto` của log-service. Ngày là RFC3339 có offset. */
export interface AuditClientApp {
  id: number;
  appCode: string;
  appName: string;
  description: string | null;
  /** 1 = Đang dùng · 0 = Ngừng dùng. */
  status: number;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

/** Body ghi. Khi sửa `appCode` có thể gửi nhưng phải bằng mã đang lưu (backend giữ mã bất biến). */
export interface AuditClientAppWrite {
  appCode: string;
  appName: string;
  description: string | null;
  status: number;
}

/** Bộ lọc — `keyword` khớp CHỨA appCode/appName, không phân biệt hoa thường. */
export interface AuditClientAppSearchCriteria {
  keyword?: string;
  status?: number | null;
}

export interface AuditClientAppSearchParams extends AuditClientAppSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface AuditClientAppPageResponse {
  content: AuditClientApp[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
  numberOfElements: number;
}

export type AuditClientAppDialogMode = 'add' | 'edit' | 'view';

export interface AuditClientAppFormDialogData {
  mode: AuditClientAppDialogMode;
  editData?: AuditClientApp;
}

export interface AuditClientAppDialogResult {
  record?: AuditClientApp;
  /** Mode lúc BẤM LƯU (mở ở `view` rồi bấm Sửa thì là `edit`). */
  savedMode?: AuditClientAppDialogMode;
  deleteRequested?: boolean;
}
