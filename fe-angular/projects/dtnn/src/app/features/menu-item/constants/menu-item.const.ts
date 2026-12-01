export const MENU_ITEM_REQUEST_ID = {
  SEARCH: 'MENU_ITEM_SEARCH',
  BY_ID: 'MENU_ITEM_BY_ID',
  CREATE: 'MENU_ITEM_CREATE',
  UPDATE: 'MENU_ITEM_UPDATE',
  DELETE: 'MENU_ITEM_DELETE',
  ROOTS: 'MENU_ITEM_ROOTS',
  SUMMARY: 'MENU_ITEM_SUMMARY',
} as const;

export const MENU_ITEM_ACTIVE = 1;
export const MENU_ITEM_INACTIVE = 0;

export const MENU_ITEM_DEFAULT_PAGE_SIZE = 10;
export const MENU_ITEM_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

export const MENU_ITEM_DEFAULT_SORT = {
  sortField: 'sortOrder',
  sortDirection: 'ASC',
};

export const MENU_ITEM_DEFAULT_SORT_ORDER = 99;

// Phân hệ (MODULE_CODE): KHÔNG khai cứng nữa — AP_DOMAIN TYPE=MODULE_CODE qua MenuModuleOptionService, đổi 26/10.

// Loại hàng / Hình thức: KHÔNG khai cứng ở đây nữa — lấy từ ProcessOptionService (AP_DOMAIN `{MENU_CODE}_CATEGORY_CODE` +
// `{MENU_CODE}_METHOD_{nhóm}`), đổi 26/10.
