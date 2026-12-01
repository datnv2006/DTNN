/**
 * Danh mục Điểm kết nối (ITG_ENDPOINT) — cửa duy nhất cho mọi dữ liệu động: nạp danh sách chọn
 * (nội bộ), lấy dữ liệu điền form (bên thứ 3), gửi đi (QLVB).
 */
export const ENDPOINT_CONFIG_REQUEST_ID = {
  SEARCH: 'ENDPOINT_CONFIG_SEARCH',
  CREATE: 'ENDPOINT_CONFIG_CREATE',
  UPDATE: 'ENDPOINT_CONFIG_UPDATE',
  DELETE: 'ENDPOINT_CONFIG_DELETE',
  ACTIVE: 'ENDPOINT_CONFIG_ACTIVE',
  USED_BY: 'ENDPOINT_CONFIG_USED_BY',
  SUMMARY: 'ENDPOINT_CONFIG_SUMMARY',
} as const;

/** Khớp CK_ITG_ENDPOINT_1 — sai giá trị là backend chặn ngay. */
export const ENDPOINT_TYPE = {
  INTERNAL_LOOKUP: 'INTERNAL_LOOKUP',
  EXTERNAL_LOOKUP: 'EXTERNAL_LOOKUP',
  EXTERNAL_SEND: 'EXTERNAL_SEND',
  EXTERNAL_SYNC: 'EXTERNAL_SYNC',
} as const;

export const ENDPOINT_TYPE_OPTIONS = [
  { value: ENDPOINT_TYPE.INTERNAL_LOOKUP, label: 'endpointConfig.type.internalLookup' },
  { value: ENDPOINT_TYPE.EXTERNAL_LOOKUP, label: 'endpointConfig.type.externalLookup' },
  { value: ENDPOINT_TYPE.EXTERNAL_SEND, label: 'endpointConfig.type.externalSend' },
  { value: ENDPOINT_TYPE.EXTERNAL_SYNC, label: 'endpointConfig.type.externalSync' },
];

/** diem-ket-noi.md §4.2 / §6 #4: chỉ GET · POST · PUT — backend cũng chặn phương thức khác. */
export const ENDPOINT_HTTP_METHOD_OPTIONS = ['GET', 'POST', 'PUT'].map((method) => ({
  value: method,
  label: method,
}));

/** Khớp `AuthType.NONE` của backend — dữ liệu có sẵn (vd SIGN_PDF) mang giá trị này. */
export const ENDPOINT_AUTH_NONE = 'NONE';

/**
 * Mọi kiểu xác thực. Để trống = đi theo phiên đăng nhập của người dùng — chỉ điểm NỘI BỘ có lựa
 * chọn này (và là lựa chọn duy nhất, bắt buộc).
 */
export const ENDPOINT_AUTH_TYPE_OPTIONS = [
  { value: '', label: 'endpointConfig.auth.session' },
  { value: ENDPOINT_AUTH_NONE, label: 'endpointConfig.auth.none' },
  { value: 'BASIC', label: 'Basic' },
  { value: 'BEARER', label: 'Bearer' },
  { value: 'API_KEY', label: 'API Key' },
];

/**
 * Điểm bên thứ 3 không đi theo phiên (backend không chuyển tiếp token người dùng ra ngoài): để trống
 * nghĩa là không gắn xác thực, nên bỏ lựa chọn "Theo phiên đăng nhập" kẻo hiểu nhầm.
 */
export const ENDPOINT_EXTERNAL_AUTH_TYPE_OPTIONS = ENDPOINT_AUTH_TYPE_OPTIONS.filter((option) => option.value !== '');

/** Trống hoặc NONE = điểm không khai xác thực riêng (backend coi hai giá trị như nhau). */
export const hasOwnAuth = (authType: string | null | undefined): boolean =>
  !!authType && authType.toUpperCase() !== ENDPOINT_AUTH_NONE;

/** Những ô xác thực đi kèm một kiểu xác thực. */
export interface EndpointAuthFields {
  /** Tài khoản (`AUTH_USERNAME`). */
  username: boolean;
  /** Tên header khoá (`API_KEY_HEADER`). */
  apiKeyHeader: boolean;
  /** Bí mật (`CREDENTIAL_ENC`). */
  credential: boolean;
}

/**
 * Ô xác thực hiện theo kiểu (diem-ket-noi.md §4.3, PM-638): trống/NONE → không ô nào; BASIC → Tài
 * khoản + Bí mật; BEARER → chỉ Bí mật; API_KEY → Tên header khoá + Bí mật. Ô ẩn không gửi lên.
 */
export const authFieldsFor = (authType: string | null | undefined): EndpointAuthFields => {
  switch ((authType ?? '').toUpperCase()) {
    case 'BASIC':
      return { username: true, apiKeyHeader: false, credential: true };
    case 'BEARER':
      return { username: false, apiKeyHeader: false, credential: true };
    case 'API_KEY':
      return { username: false, apiKeyHeader: true, credential: true };
    default:
      return { username: false, apiKeyHeader: false, credential: false };
  }
};

export const ENDPOINT_CONFIG_ACTIVE = 1;
export const ENDPOINT_CONFIG_INACTIVE = 0;

/** Hiệu lực / Hết hiệu lực — quy ước danh mục §5, dùng cho ô lọc và ô Trạng thái của popup. */
export const ENDPOINT_STATUS_OPTIONS = [
  { value: ENDPOINT_CONFIG_ACTIVE, label: 'endpointConfig.status.active' },
  { value: ENDPOINT_CONFIG_INACTIVE, label: 'endpointConfig.status.inactive' },
];

/**
 * Giới hạn từng ô — khớp DDL `ITG_ENDPOINT` (`VARCHAR2(n)` tính theo BYTE, `NUMBER(5)`, `NUMBER(6)`)
 * và `EndpointConfigConstants` của backend. Lệch thì backend vẫn chặn, nhưng người dùng chỉ biết
 * lúc bấm Lưu.
 */
export const ENDPOINT_CONFIG_LIMITS = {
  code: 100,
  name: 500,
  baseUrl: 1000,
  path: 2000,
  contentType: 100,
  authUsername: 200,
  apiKeyHeader: 100,
  // Bản RÕ: cột 2000 byte giữ bản mã ENC(v2:...) dài hơn bản rõ — khớp MAX_CREDENTIAL_PLAIN của backend (PM-637).
  credential: 1400,
  valueField: 60,
  labelField: 60,
  retryMax: 99_999,
  cacheMax: 999_999,
} as const;

export const ENDPOINT_CONFIG_DEFAULT_PAGE_SIZE = 10;

export const ENDPOINT_CONFIG_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

export const ENDPOINT_CONFIG_DEFAULT_SORT = {
  sortField: 'code',
  sortDirection: 'ASC',
} as const;

/** Mặc định của prototype khi thêm mới: điểm nội bộ, cache 600s, cặp id/name. */
export const ENDPOINT_CONFIG_DEFAULTS = {
  endpointType: ENDPOINT_TYPE.INTERNAL_LOOKUP,
  httpMethod: 'GET',
  cacheTtlSec: 600,
  valueField: 'id',
  labelField: 'name',
  retry: 0,
  active: ENDPOINT_CONFIG_ACTIVE,
} as const;

/** Điểm nội bộ phải đi theo phiên đăng nhập, nếu không là mất phân quyền dữ liệu. */
export const isInternalLookup = (endpointType: string | null | undefined): boolean =>
  endpointType === ENDPOINT_TYPE.INTERNAL_LOOKUP;

/**
 * Hai loại LOOKUP — thiết kế DB (mục 6.4) ghi Khóa giá trị/Khóa nhãn "bắt buộc với 2 loại LOOKUP":
 * thiếu thì dropdown dựng được nhưng chọn xong không biết lưu gì, hoặc chỉ hiện mã trần.
 * Cache cũng chỉ có nghĩa với 2 loại này (điểm gửi đi không có kết quả để giữ lại).
 */
export const isLookup = (endpointType: string | null | undefined): boolean =>
  endpointType === ENDPOINT_TYPE.INTERNAL_LOOKUP || endpointType === ENDPOINT_TYPE.EXTERNAL_LOOKUP;

/** Nhãn của từng kiểu "Dùng ở" — khớp `usageType` backend trả về. */
export const ENDPOINT_USAGE_LABEL: Readonly<Record<string, string>> = {
  FIELD_KEY: 'endpointConfig.usage.fieldKey',
  DOC_TYPE_FIELD: 'endpointConfig.usage.docTypeField',
  DOC_TYPE_GRID: 'endpointConfig.usage.docTypeGrid',
  DOC_TYPE_LOOKUP: 'endpointConfig.usage.docTypeLookup',
};
