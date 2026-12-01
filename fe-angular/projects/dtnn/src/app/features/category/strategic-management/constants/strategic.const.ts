export const STRATEGIC_REQUEST_ID = {
  SEARCH: 'STRATEGIC_SEARCH',
  CREATE: 'STRATEGIC_CREATE',
  UPDATE: 'STRATEGIC_UPDATE',
  DELETE: 'STRATEGIC_DELETE',
  IMPORT_EXCEL: 'STRATEGIC_IMPORT_EXCEL',
  EXPORT_EXCEL: 'STRATEGIC_EXPORT_EXCEL',
  BY_TYPE_ACTIVE: 'STRATEGIC_BY_TYPE_ACTIVE',
  TEMPLATE: 'STRATEGIC_TEMPLATE',
} as const;

// STRATEGIC rows of this type feed the Status dropdown across every "danh mục" screen (self-referential).
export const STRATEGIC_COMMON_STATUS_TYPE = 'COMMON_STATUS';

/** `STRATEGIC.STATUS NUMBER(1)` — 1 = Hiệu lực, 0 = Hết hiệu lực (database-design.md §6.2). */
export const STRATEGIC_STATUS = {
  ACTIVE: 1,
  INACTIVE: 0,
} as const;

export const STRATEGIC_DEFAULT_PAGE_SIZE = 10;

/** Rule §11.6: mặc định 10, tuỳ chọn 5 / 10 / 20 / 50 / 100. */
export const STRATEGIC_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

/**
 * Sắp xếp mặc định gửi lên server (Rule §11.6).
 *
 * `createdAt DESC` là bắt buộc — nó quyết định bản ghi nào rơi vào trang 1. Kèm `id DESC` làm
 * khoá phụ vì `CREATED_AT` là `DATE` của Oracle, chỉ tới GIÂY: nhiều bản ghi tạo cùng giây sẽ
 * đảo thứ tự giữa các lần gọi, gây trùng/thiếu dòng khi lật trang.
 */
export const STRATEGIC_DEFAULT_SORT = {
  sortField: 'createdAt',
  sortDirection: 'DESC',
} as const;

/** Khoá phụ, luôn đi kèm sort mặc định. */
export const STRATEGIC_TIE_BREAK_SORT = {
  field: 'id',
  direction: 'DESC',
} as const;

/**
 * `maxLength` lấy đúng độ dài cột DB (Rule §11.4 · `Document/database/database-design.md` §6.2):
 * `TYPE VARCHAR2(100)` · `CODE VARCHAR2(100)` · `NAME VARCHAR2(500)` · `VALUE VARCHAR2(500)`.
 */
export const STRATEGIC_MAX_LENGTH = {
  CODE: 50,
  NAME: 100,
  reserveTarget: 50,
  content: 1000,
} as const;
