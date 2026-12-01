export const REGULATION_TYPE_REQUEST_ID = {
  SEARCH: 'REGULATION_TYPE_SEARCH',
  CREATE: 'REGULATION_TYPE_CREATE',
  UPDATE: 'REGULATION_TYPE_UPDATE',
  DELETE: 'REGULATION_TYPE_DELETE',
  BY_TYPE_ACTIVE: 'REGULATION_TYPE_BY_TYPE_ACTIVE',
  BY_GOODS_CATEGORY: 'REGULATION_TYPE_BY_GOODS_CATEGORY',
  IMPORT: 'REGULATION_TYPE_IMPORT',
  EXPORT: 'REGULATION_TYPE_EXPORT',
  EXPORT_TEMPLATE: 'REGULATION_TYPE_EXPORT_TEMPLATE',
} as const;

export const REGULATION_TYPE_COMMON_STATUS_TYPE = 'COMMON_STATUS';

export const REGULATION_TYPE_CODE_TYPE = 'MINISTRY';

export const REGULATION_TYPE_STATUS = {
  ACTIVE: 1,
  INACTIVE: 0,
} as const;

export const REGULATION_TYPE_DEFAULT_PAGE_SIZE = 10;

export const REGULATION_TYPE_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

//Sort theo ngày tạo
export const REGULATION_TYPE_DEFAULT_SORT = {
  sortField: 'createdAt',
  sortDirection: 'DESC',
} as const;

//Sort theo id nếu created == nhau để đảm bảo tính toàn vẹn theo thứ tự
export const REGULATION_TYPE_TIE_BREAK_SORT = {
  field: 'id',
  direction: 'DESC',
} as const;

export const REGULATION_TYPE_MAX_LENGTH = {
  docCode: 100,
  standardTypeOther: 100,
  symbol: 100,
  docName: 255,
  note: 1000,
  search: 500,
  circularNo: 100,
} as const;
