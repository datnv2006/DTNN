export const API_CONFIG_REQUEST_ID = {
  SEARCH: 'REPORT_API_SEARCH',
  DETAIL: 'REPORT_API_DETAIL',
  CREATE: 'REPORT_API_CREATE',
  UPDATE: 'REPORT_API_UPDATE',
  DELETE: 'REPORT_API_DELETE',
  OPTIONS: 'REPORT_API_OPTIONS',
} as const;

export const API_CONFIG_DEFAULT_SORT = {
  sortField: 'reportApiId',
  sortDirection: 'DESC',
} as const;

/** Loại nguồn API — khớp hằng `TYPE_*` của `ReportApiServiceImpl` bên backend. */
export const API_SOURCE_TYPE = {
  JSON: 1,
  SQL: 2,
  REST: 3,
  PROCEDURE: 4,
} as const;

/** Nhãn qua i18n, không hardcode chữ trong component (Rule §9). */
export const API_SOURCE_TYPE_OPTION_KEYS = [
  { labelKey: 'reportApi.type.json', value: API_SOURCE_TYPE.JSON },
  { labelKey: 'reportApi.type.sql', value: API_SOURCE_TYPE.SQL },
  { labelKey: 'reportApi.type.rest', value: API_SOURCE_TYPE.REST },
  { labelKey: 'reportApi.type.procedure', value: API_SOURCE_TYPE.PROCEDURE },
];

/** Độ dài theo ĐÚNG cột DB (`database-design.md` §4·G, bảng REPORT_API). */
export const API_CONFIG_MAX_LENGTH = {
  CODE: 50,
  NAME: 250,
  DESCRIPTION: 500,
  CONTENTS: 1000,
} as const;
