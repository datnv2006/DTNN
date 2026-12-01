export interface EndpointConfig {
  id: number;
  code: string;
  name?: string;
  /** INTERNAL_LOOKUP · EXTERNAL_LOOKUP · EXTERNAL_SEND. */
  endpointType: string;

  baseUrl: string;
  path?: string;
  httpMethod: string;
  contentType?: string;

  /** Phần tích hợp (CLOB) — FreeMarker `${input.*}` / JsonPath. Xem diem-ket-noi.md §4. */
  headerTemplate?: string | null;
  requestTemplate?: string | null;
  responseExtract?: string | null;
  resultCheck?: string | null;
  /** Không có ô trên màn — chỉ chở qua để lưu không xoá trắng (QLVB_SEND dùng filePartName). */
  filePartName?: string | null;
  signingEnabled?: number | null;
  idempotencyEnabled?: number | null;

  authType?: string | null;
  authUsername?: string;
  apiKeyHeader?: string;

  retry?: number | null;
  cacheTtlSec?: number | null;
  valueField?: string;
  labelField?: string;

  active: number;

  /** Số chỗ đang trỏ vào điểm này (cột "Dùng ở") — backend tính, client không gửi lên. */
  usedByCount?: number;

  createdBy?: string;
  createdAt?: string;
  updatedBy?: string;
  updatedAt?: string;
}

export interface EndpointConfigSearchCriteria {
  code?: string | null;
  name?: string | null;
  endpointType?: string | null;
  active?: number | null;
  keyword?: string | null;
}

export interface EndpointConfigSearchParams extends EndpointConfigSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

/**
 * Bí mật xác thực CHỈ đi một chiều lên server: backend không bao giờ trả `credentialEnc` về, nên
 * để trống khi sửa là giữ nguyên bí mật cũ.
 */
export interface EndpointConfigRequest {
  id?: number;
  code: string;
  name?: string;
  endpointType: string;

  baseUrl: string;
  path?: string;
  httpMethod: string;
  contentType?: string | null;

  /** Phần tích hợp (CLOB) — FreeMarker `${input.*}` / JsonPath. Xem diem-ket-noi.md §4. */
  headerTemplate?: string | null;
  requestTemplate?: string | null;
  responseExtract?: string | null;
  resultCheck?: string | null;
  /** Không có ô trên màn — chỉ chở qua để lưu không xoá trắng (QLVB_SEND dùng filePartName). */
  filePartName?: string | null;
  signingEnabled?: number | null;
  idempotencyEnabled?: number | null;

  authType?: string | null;
  authUsername?: string;
  apiKeyHeader?: string;
  credentialEnc?: string;

  retry?: number | null;
  cacheTtlSec?: number | null;
  valueField?: string;
  labelField?: string;

  active: number;
}

export interface EndpointConfigPageResponse {
  content: EndpointConfig[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
}

/** `view` dùng lại đúng popup này ở chế độ chỉ đọc — prototype có nút xem chi tiết ở mỗi dòng. */
export type EndpointConfigDialogMode = 'add' | 'edit' | 'view';

export interface EndpointConfigFormDialogData {
  mode: EndpointConfigDialogMode;
  editData?: EndpointConfig;
}

/**
 * Dòng tổng cuối bảng — đếm CẢ danh mục (không theo bộ lọc/trang), đúng như prototype.
 * `external` gộp cả lấy dữ liệu lẫn gửi đi, prototype gọi chung là "bên thứ 3".
 */
export interface EndpointSummary {
  total: number;
  internal: number;
  external: number;
}

/** Một chỗ đang trỏ vào điểm kết nối, hiện ở popup khi sửa. */
export interface EndpointUsage {
  /** FIELD_KEY · DOC_TYPE_FIELD · DOC_TYPE_GRID · DOC_TYPE_LOOKUP. */
  usageType: string;
  refCode: string;
  refName?: string;
}
