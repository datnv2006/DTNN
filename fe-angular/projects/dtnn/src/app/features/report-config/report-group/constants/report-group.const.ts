export const REPORT_GROUP_REQUEST_ID = {
  SEARCH: 'REPORT_GROUP_SEARCH',
  DETAIL: 'REPORT_GROUP_DETAIL',
  CREATE: 'REPORT_GROUP_CREATE',
  UPDATE: 'REPORT_GROUP_UPDATE',
  DELETE: 'REPORT_GROUP_DELETE',
  OPTIONS: 'REPORT_GROUP_OPTIONS',
} as const;

export const REPORT_GROUP_DEFAULT_SORT = {
  sortField: 'reportGroupId',
  sortDirection: 'DESC',
} as const;

/** Độ dài theo ĐÚNG cột DB (`database-design.md` §4·G, bảng REPORT_GROUP). */
export const REPORT_GROUP_MAX_LENGTH = {
  CODE: 50,
  NAME: 250,
  DESCRIPTION: 500,
} as const;
