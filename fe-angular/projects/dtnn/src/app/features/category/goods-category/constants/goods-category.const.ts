export const GOODS_CATEGORY_REQUEST_ID = {
  SEARCH: 'goodsCategory.search',
  CREATE: 'goodsCategory.create',
  UPDATE: 'goodsCategory.update',
  DELETE: 'goodsCategory.delete',
  IMPORT: 'goodsCategory.import',
  EXPORT: 'goodsCategory.export',
  TEMPLATE: 'goodsCategory.template',
};

export const GOODS_CATEGORY_DEFAULT_PAGE_SIZE = 10;
/**
 * Bộ tuỳ chọn số bản ghi/trang — **hanx chốt 2026-09-23: chỉ 10 / 20 / 50**.
 *
 * ⚠️ LỆCH `Rule/frontend-angular.md` §11.6 ("**Bắt buộc** ... tuỳ chọn 5 / 10 / 20 / 50 / 100"),
 * lệch có chủ ý. Cùng đợt với `AP_DOMAIN_PAGE_SIZE_OPTIONS` — xem giải thích đầy đủ ở
 * `category/ap-domain/constants/ap-domain.const.ts`.
 */
export const GOODS_CATEGORY_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];
export const GOODS_CATEGORY_DEFAULT_SORT = { sortField: 'createdAt', sortDirection: 'DESC' };

/** `AP_DOMAIN.TYPE` của dropdown Mục đích. */
export const GOODS_CATEGORY_PURPOSE_TYPE = 'PURPOSE';
/** Mã Mục đích "Khác" — chọn mã này thì phải nhập thêm `purposeOther`. */
export const GOODS_CATEGORY_PURPOSE_OTHER_CODE = 'KHAC';

export const DEFAULT_MINISTRY_OPTIONS = [
  { value: 'BTC', label: 'BTC - Bộ Tài chính' },
  { value: 'BQP', label: 'BQP - Bộ Quốc phòng' },
  { value: 'BCA', label: 'BCA - Bộ Công an' },
  { value: 'BNNPTNT', label: 'BNNPTNT - Bộ Nông nghiệp và Phát triển nông thôn' },
  { value: 'BCT', label: 'BCT - Bộ Công Thương' },
  { value: 'BYT', label: 'BYT - Bộ Y tế' },
  { value: 'BGTVT', label: 'BGTVT - Bộ Giao thông vận tải' },
];

/**
 * Độ dài tối đa các trường theo schema CSDL và MPI:
 * CATEGORY_CODE VARCHAR2(50) · GOODS_CLASS_NAME VARCHAR2(100) · MINISTRY_CODE VARCHAR2(20) · DESCRIPTION VARCHAR2(1000).
 */
export const GOODS_CATEGORY_MAX_LENGTH = {
  CATEGORY_CODE: 50,
  CATEGORY_NAME: 100,
  GOODS_CLASS_NAME: 100,
  MINISTRY_CODE: 20,
  PURPOSE_OTHER: 100,
  DESCRIPTION: 1000,
} as const;

/** Mã loại hàng nhập tay: chữ in hoa, số, `_`, `-` — khớp `CATEGORY_CODE_PATTERN` ở category-service. */
export const GOODS_CATEGORY_CODE_PATTERN = /^[A-Z0-9_-]+$/;
