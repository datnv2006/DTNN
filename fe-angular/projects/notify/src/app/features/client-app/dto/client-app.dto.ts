/** Khớp `NtfClientAppDto` của backend (notify-service). Không thêm/bớt field ở đây. */
export interface NtfClientApp {
  id: number;
  appCode: string;
  appName: string;
  /** 'WEB' | 'MOBILE' hoặc mã kênh khác (backend có thể mở rộng). */
  channelCode: string;
  baseUrl: string | null;
  moduleCodes: string[];
  /** Chỉ đọc — project_id lấy từ file khoá lúc lưu. */
  fcmProjectId?: string | null;
  /** Chỉ đọc — API KHÔNG bao giờ trả lại nội dung khoá. */
  hasCredential?: boolean;
  status: number;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

/** Body ghi (create/update). Hai field credential là WRITE-ONLY. */
export interface NtfClientAppWrite {
  appCode: string;
  appName: string;
  channelCode: string;
  baseUrl: string | null;
  moduleCodes: string[];
  status: number;
  /** Toàn bộ nội dung file `.json`; bỏ trống khi sửa = giữ khoá cũ. */
  credentialJson?: string | null;
  /** `true` = xoá khoá đang có. */
  clearCredential?: boolean;
}

/** Bộ lọc — khớp `NtfClientAppFilterRequest`. */
export interface ClientAppSearchCriteria {
  keyword?: string;
  channelCode?: string;
  moduleCode?: string;
  status?: number;
}

export interface ClientAppSearchParams extends ClientAppSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface ClientAppPageResponse {
  content: NtfClientApp[];
  pageNumber: number;
  pageSize: number;
  totalPages: number;
  totalElements: number;
}

export type ClientAppDialogMode = 'add' | 'edit' | 'view';

export interface ClientAppDialogResult {
  record?: NtfClientApp;
}

/** 1 dòng `AP_DOMAIN` dùng đổ dropdown. */
export interface ApDomainOption {
  code: string;
  name: string;
  value?: string | null;
}

export interface ClientAppFormDialogData {
  mode: ClientAppDialogMode;
  editData?: NtfClientApp;
  modules: ApDomainOption[];
}
