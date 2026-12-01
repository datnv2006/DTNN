export interface DocFieldKeyOption {
  value: string;
  label: string;
}

export interface DocFieldKeyPageSizeOption {
  value: number;
  label: string;
}

export const DOC_FIELD_KEY_REQUEST_ID = {
  search: 'DOC_FIELD_KEY_SEARCH',
  byId: 'DOC_FIELD_KEY_BY_ID',
  summary: 'DOC_FIELD_KEY_SUMMARY',
  usedBy: 'DOC_FIELD_KEY_USED_BY',
  create: 'DOC_FIELD_KEY_CREATE',
  update: 'DOC_FIELD_KEY_UPDATE',
  delete: 'DOC_FIELD_KEY_DELETE',
} as const;

export const DOC_FIELD_KEY_ACTIVE = 1;
export const DOC_FIELD_KEY_INACTIVE = 0;

export const DOC_FIELD_KEY_DEFAULT_PAGE_SIZE = 10;
export const DOC_FIELD_KEY_PAGE_SIZE_OPTIONS: DocFieldKeyPageSizeOption[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

/** Mặc định sắp theo mã khoá — khớp `DocFieldKeyServiceImpl.searchDocFieldKeys`. */
export const DOC_FIELD_KEY_DEFAULT_SORT = {
  sortField: 'fieldKey',
  sortDirection: 'ASC',
};

/** AP_DOMAIN.TYPE nguồn của dropdown "Vai liên kết chứng từ" — xem `ddl-va-erd.md` §4.1. */
export const DOC_LINK_TYPE_DOMAIN = 'LINK_TYPE';

/** Khớp `DATA_TYPES` của `DocFieldKeyServiceImpl`. */
export const DATA_TYPE_OPTIONS: DocFieldKeyOption[] = [
  { value: 'STRING', label: 'docFieldKey.dataType.string' },
  { value: 'NUMBER', label: 'docFieldKey.dataType.number' },
  { value: 'DATE', label: 'docFieldKey.dataType.date' },
  { value: 'BOOLEAN', label: 'docFieldKey.dataType.boolean' },
  { value: 'CODE', label: 'docFieldKey.dataType.code' },
];

/** Khớp `STORAGE_VALUES` của `DocFieldKeyServiceImpl`. */
export const STORAGE_OPTIONS: DocFieldKeyOption[] = [
  { value: 'HEADER', label: 'docFieldKey.storage.header' },
  { value: 'ATTR', label: 'docFieldKey.storage.attr' },
  { value: 'CONTENT', label: 'docFieldKey.storage.content' },
  { value: 'XREF', label: 'docFieldKey.storage.xref' },
];

/** Khớp `SOURCE_KINDS` của `DocFieldKeyServiceImpl`. */
export const SOURCE_KIND_OPTIONS: DocFieldKeyOption[] = [
  { value: 'AP_DOMAIN', label: 'docFieldKey.sourceKind.apDomain' },
  { value: 'API', label: 'docFieldKey.sourceKind.api' },
  { value: 'STATIC', label: 'docFieldKey.sourceKind.static' },
  { value: 'SQL', label: 'docFieldKey.sourceKind.sql' },
];

/** Khớp `CLICK_ACTIONS` của `DocFieldKeyServiceImpl`. */
export const CLICK_ACTION_OPTIONS: DocFieldKeyOption[] = [
  { value: 'DOC_DETAIL', label: 'docFieldKey.clickAction.docDetail' },
  { value: 'PROCESS', label: 'docFieldKey.clickAction.process' },
  { value: 'REF_DOC', label: 'docFieldKey.clickAction.refDoc' },
  { value: 'CATALOG', label: 'docFieldKey.clickAction.catalog' },
  { value: 'TAB', label: 'docFieldKey.clickAction.tab' },
  { value: 'URL', label: 'docFieldKey.clickAction.url' },
  { value: 'DOWNLOAD', label: 'docFieldKey.clickAction.download' },
];

/**
 * `CLICK_ACTION` thuộc tập này thì bắt buộc `CLICK_TARGET` — khớp
 * `CLICK_ACTIONS_REQUIRE_TARGET` của `DocFieldKeyServiceImpl` (validate trước khi gửi, backend vẫn
 * là nguồn chặn thật).
 */
export const CLICK_ACTIONS_REQUIRE_TARGET: Set<string> = new Set(['REF_DOC', 'CATALOG', 'TAB', 'URL']);

/** `STORAGE=XREF` bắt buộc `LINK_TYPE` — khớp CK_DOC_FIELD_KEY_5. */
export const STORAGE_REQUIRES_LINK_TYPE = 'XREF';
