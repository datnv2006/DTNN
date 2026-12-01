export const INSPECTION_ORG_REQUEST_ID = {
  SEARCH: 'inspectionOrg.search',
  CREATE: 'inspectionOrg.create',
  UPDATE: 'inspectionOrg.update',
  DELETE: 'inspectionOrg.delete',
  IMPORT: 'inspectionOrg.import',
  EXPORT: 'inspectionOrg.export',
  TEMPLATE: 'inspectionOrg.template',
};

export const INSPECTION_ORG_DEFAULT_PAGE_SIZE = 10;

/**
 * Tuỳ chọn số bản ghi/trang: 10 / 20 / 50 — theo quyết định chung của các màn danh mục
 * (xem `GOODS_CATEGORY_PAGE_SIZE_OPTIONS`). Prototype có thêm 5/trang, bỏ để thống nhất toàn app.
 */
export const INSPECTION_ORG_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

export const INSPECTION_ORG_DEFAULT_SORT = { sortField: 'createdAt', sortDirection: 'DESC' };

/** `AP_DOMAIN.TYPE` các danh mục màn này dùng. */
export const INSPECTION_ORG_AP_DOMAIN = {
  ORG_TYPE: 'ORG_TYPE',
  PROVINCE: 'VN_PROVINCE',
  /** Phường/Xã: `DESCRIPTION` = `CODE` của tỉnh cha trong `VN_PROVINCE`. */
  WARD: 'VN_WARD',
} as const;

/** Mã "Khác" trong Loại tổ chức — chỉ khi tick mới hiện ô "Loại tổ chức (khác)". */
export const INSPECTION_ORG_OTHER_TYPE_CODE = 'Khac';

/** Ô Loại tổ chức trên danh sách: quá số nhãn này thì hiện N nhãn đầu + `; ...` (như prototype). */
export const INSPECTION_ORG_LIST_MAX_TYPE_LABELS = 2;

/**
 * Độ dài tối đa theo form (`danh_muc_TCGD.md` §3.2) — cột DB gấp 3 vì Oracle đếm BYTE.
 * Backend kiểm lại cùng các giới hạn này.
 */
export const INSPECTION_ORG_MAX_LENGTH = {
  TAX_CODE: 20,
  NAME: 200,
  SHORT_NAME: 50,
  ORG_TYPE_OTHER: 200,
  REPRESENTATIVE: 100,
  REPRESENTATIVE_ID_NO: 12,
  ADDRESS: 300,
  PHONE: 20,
  EMAIL: 100,
  WEBSITE: 100,
  REGISTRATION_NO: 50,
  NOTE: 500,
} as const;

/** Khớp quy tắc backend (`InspectionOrgServiceImpl`): email đúng định dạng; SĐT chỉ chữ số và `+ ( ) - .`. */
export const INSPECTION_ORG_PATTERN = {
  EMAIL: /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/,
  PHONE: /^[0-9+().\-\s]+$/,
} as const;
