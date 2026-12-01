export const DOC_TYPE_REQUEST_ID = {
  // biome-ignore lint/style/useNamingConvention: Constant keys
  SEARCH: 'DOC_TYPE_SEARCH',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  TREE: 'DOC_TYPE_TREE',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  BY_ID: 'DOC_TYPE_BY_ID',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  CREATE: 'DOC_TYPE_CREATE',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  UPDATE: 'DOC_TYPE_UPDATE',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  DELETE: 'DOC_TYPE_DELETE',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  COPY: 'DOC_TYPE_COPY',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  COPY_TARGETS: 'DOC_TYPE_COPY_TARGETS',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  UPDATE_CONFIG: 'DOC_TYPE_UPDATE_CONFIG',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  SCAN_TEMPLATE: 'DOC_TYPE_SCAN_TEMPLATE',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  REFRESH_CACHE: 'DOC_TYPE_REFRESH_CACHE',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  GET_ACTIVE_AP_DOMAINS: 'DOC_TYPE_GET_ACTIVE_AP_DOMAINS',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  EXPORT_EXCEL: 'DOC_TYPE_EXPORT_EXCEL',
  // biome-ignore lint/style/useNamingConvention: Constant keys
  IMPORT_EXCEL: 'DOC_TYPE_IMPORT_EXCEL',
  DOWNLOAD_TEMPLATE: 'DOC_TYPE_DOWNLOAD_TEMPLATE',
} as const;

// AP_DOMAIN rows of this type feed the Status dropdown
// across every "danh mục" screen.
export const DOC_TYPE_COMMON_STATUS_TYPE = 'COMMON_STATUS';

export const DOC_TYPE_DEFAULT_PAGE_SIZE = 10;

export const DOC_TYPE_PAGE_SIZE_OPTIONS: { value: number; label: string }[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

export const DOC_TYPE_DEFAULT_SORT = {
  sortField: 'createdAt',
  sortDirection: 'DESC',
} as const;

// =============================================================================
// Enum của 7 tab cấu hình — khớp `ENUM` của prototype (config-field/shared/proto-data.js)
// và các Set hằng ở backend (DocTypeServiceImpl / *Sync).
// =============================================================================

export const DOC_TYPE_TABS = [
  { id: 'gen', labelKey: 'docType.tabs.general', icon: 'pi pi-info-circle' },
  { id: 'beh', labelKey: 'docType.tabs.behaviour', icon: 'pi pi-bolt' },
  { id: 'sec', labelKey: 'docType.tabs.sections', icon: 'pi pi-th-large' },
  { id: 'fld', labelKey: 'docType.tabs.fields', icon: 'pi pi-pencil' },
  { id: 'grd', labelKey: 'docType.tabs.grids', icon: 'pi pi-table' },
  { id: 'rul', labelKey: 'docType.tabs.rules', icon: 'pi pi-shield' },
  { id: 'lkp', labelKey: 'docType.tabs.lookups', icon: 'pi pi-cloud-download' },
  { id: 'tpl', labelKey: 'docType.tabs.template', icon: 'pi pi-print' },
  { id: 'lst', labelKey: 'docType.tabs.listCols', icon: 'pi pi-list' },
] as const;

export const STOCK_EFFECT_OPTIONS = [
  { value: 'NONE', label: 'docType.stockEffect.none' },
  { value: 'IN', label: 'docType.stockEffect.in' },
  { value: 'OUT', label: 'docType.stockEffect.out' },
  { value: 'TRANSFER', label: 'docType.stockEffect.transfer' },
  { value: 'ADJUST', label: 'docType.stockEffect.adjust' },
];

export const STOCK_POST_ON_OPTIONS = [
  { value: 'APPROVED', label: 'docType.stockPostOn.approved' },
  { value: 'CONFIRMED', label: 'docType.stockPostOn.confirmed' },
  { value: 'CREATED', label: 'docType.stockPostOn.created' },
];

/**
 * 7 mã khối gợi ý của ô "Thêm khối" (cau-hinh-chung-tu.md §4.3). Tên hiển thị ở khoá i18n
 * `docType.sectionPreset.{MÃ}`; ẩn mã đã dùng trong chứng từ.
 */
export const SECTION_PRESET_CODES = [
  'BASIS',
  'GENERAL',
  'CONTRACT',
  'QUALITY',
  'CONCLUSION',
  'PRINT',
  'ATTACH',
] as const;

/**
 * Mẫu lưới của ô "Thêm lưới" (cau-hinh-chung-tu.md §4.5). Tên ở khoá i18n `docType.gridTemplate.{MÃ}`.
 * Cột không có trong Từ điển trường sẽ bị bỏ khi thêm (backend chặn khoá không tồn tại).
 */
export const GRID_TEMPLATES: readonly {
  code: string;
  sourceKind: string;
  hasTotalRow: number;
  allowImportXls: number;
  cols: readonly string[];
  params: readonly { paramName: string; fromFieldKey?: string; fixedValue?: string }[];
}[] = [
  {
    code: 'GOODS',
    sourceKind: 'MANUAL',
    hasTotalRow: 1,
    allowImportXls: 0,
    cols: ['GOODS_ID', 'WAREHOUSE_ID', 'DOC_QTY', 'ACTUAL_QTY', 'UOM', 'UNIT_PRICE'],
    params: [],
  },
  {
    code: 'SERIAL',
    sourceKind: 'STOCK',
    hasTotalRow: 0,
    allowImportXls: 1,
    cols: ['SERIAL_NO', 'GOODS_ID', 'WAREHOUSE_ID', 'UOM', 'ACTUAL_QTY'],
    params: [
      { paramName: 'warehouseId', fromFieldKey: 'WAREHOUSE_ID' },
      { paramName: 'status', fixedValue: 'IN_STOCK' },
    ],
  },
  {
    code: 'WEIGH',
    sourceKind: 'MANUAL',
    hasTotalRow: 1,
    allowImportXls: 1,
    cols: ['GOODS_ID', 'WAREHOUSE_ID', 'DOC_QTY', 'ACTUAL_QTY', 'UOM'],
    params: [],
  },
];

export const COL_COUNT_OPTIONS = [
  { value: 1, label: 'docType.colCount.one' },
  { value: 2, label: 'docType.colCount.two' },
  { value: 3, label: 'docType.colCount.three' },
];

/**
 * Kiểu ô nhập của MỘT trường trên form — chỉ còn là GIÁ TRỊ MẶC ĐỊNH (fallback). Nguồn chính là AP_DOMAIN
 * TYPE=FIELD_WIDGET (xem `DocTypeConfigDraftStore.getWidgetOptions`), nạp lúc mở popup cấu hình; hằng này chỉ dùng khi
 * danh mục chưa được seed hoặc không tải được.
 */
export const WIDGET_OPTIONS = [
  { value: 'INPUT', label: 'docType.widget.input' },
  { value: 'NUMBER', label: 'docType.widget.number' },
  { value: 'DATE', label: 'docType.widget.date' },
  { value: 'SELECT', label: 'docType.widget.select' },
  { value: 'MULTISELECT', label: 'docType.widget.multiselect' },
  { value: 'CHECKBOX', label: 'docType.widget.checkbox' },
  { value: 'RADIO', label: 'docType.widget.radio' },
  { value: 'TOGGLE', label: 'docType.widget.toggle' },
  { value: 'TEXTAREA', label: 'docType.widget.textarea' },
  { value: 'RICHTEXT', label: 'docType.widget.richtext' },
  { value: 'FILE', label: 'docType.widget.file' },
  { value: 'LABEL', label: 'docType.widget.label' },
  { value: 'PREVIEW', label: 'docType.widget.preview' },
  { value: 'TREESELECT', label: 'docType.widget.treeselect' },
  { value: 'MULTITREESELECT', label: 'docType.widget.multitreeselect' },
];

// Nguồn danh sách chọn của MỘT trường trên form (tab "Trường trên form") KHÔNG còn hardcode ở đây —
// nạp từ AP_DOMAIN TYPE=FIELD_SOURCE_KIND, xem `DocTypeConfigDraftStore.getSourceKindOptions`.

export const GRID_SOURCE_OPTIONS = [
  { value: 'MANUAL', label: 'docType.gridSource.manual' },
  { value: 'PARENT', label: 'docType.gridSource.parent' },
  { value: 'API', label: 'docType.gridSource.api' },
  { value: 'STOCK', label: 'docType.gridSource.stock' },
  // CK_DOC_TYPE_GRID_1 nhận SQL; SOURCE_REF chứa chính câu SELECT (cau-hinh-chung-tu.md §6 #4).
  { value: 'SQL', label: 'docType.gridSource.sql' },
];

export const RULE_KIND_OPTIONS = [
  { value: 'REQUIRED', label: 'docType.ruleKind.required' },
  { value: 'MIN', label: 'docType.ruleKind.min' },
  { value: 'MAX', label: 'docType.ruleKind.max' },
  { value: 'MIN_LEN', label: 'docType.ruleKind.minLen' },
  { value: 'MAX_LEN', label: 'docType.ruleKind.maxLen' },
  { value: 'REGEX', label: 'docType.ruleKind.regex' },
  { value: 'COMPARE', label: 'docType.ruleKind.compare' },
  { value: 'UNIQUE', label: 'docType.ruleKind.unique' },
  { value: 'EXPR', label: 'docType.ruleKind.expr' },
  // Chính sách thao tác — hiện chỉ sửa 2 khoá hình thức ký/duyệt (ô Tham số có form riêng).
  { value: 'ACTION_POLICY', label: 'docType.ruleKind.actionPolicy' },
];

/** Loại luật cần thêm 1 ô tham số (`ruleParam`) — mẫu số / regex / biểu thức. */
export const RULE_KINDS_WITH_PARAM = new Set(['MIN', 'MAX', 'MIN_LEN', 'MAX_LEN', 'REGEX', 'EXPR']);

export const COMPARE_OP_OPTIONS = [
  { value: 'GT', label: '>' },
  { value: 'GTE', label: '≥' },
  { value: 'LT', label: '<' },
  { value: 'LTE', label: '≤' },
  { value: 'EQ', label: '=' },
  { value: 'NE', label: '≠' },
];

export const SEVERITY_OPTIONS = [
  { value: 'ERROR', label: 'docType.severity.error' },
  { value: 'WARN', label: 'docType.severity.warn' },
];

export const ON_EDIT_MODE_OPTIONS = [
  { value: 'KEEP_SNAPSHOT', label: 'docType.onEditMode.keepSnapshot' },
  { value: 'REFETCH', label: 'docType.onEditMode.refetch' },
  { value: 'ASK', label: 'docType.onEditMode.ask' },
];

export const FILL_MODE_OPTIONS = [
  { value: 'FILL_IF_EMPTY', label: 'docType.fillMode.fillIfEmpty' },
  { value: 'OVERWRITE', label: 'docType.fillMode.overwrite' },
];

/**
 * Khoá không nằm trong Từ điển trường nhưng mẫu in được phép đọc (cau-hinh-chung-tu.md §4.8): số/ngày của chứng từ và
 * tên người ký. Tên hiển thị ở khoá i18n `docType.templateSystemKey.{MÃ}`.
 */
export const TEMPLATE_SYSTEM_KEYS = ['DOC_NO', 'DOC_DATE', 'SIGNER_NAME'] as const;

/** Nguồn của MỘT placeholder trong mẫu in (tab "Mẫu in"). */
export const TEMPLATE_SOURCE_KIND_OPTIONS = [
  { value: 'HEADER', label: 'docType.templateSourceKind.header' },
  { value: 'ATTR', label: 'docType.templateSourceKind.attr' },
  { value: 'SIGNATURE', label: 'docType.templateSourceKind.signature' },
  { value: 'SYSTEM', label: 'docType.templateSourceKind.system' },
];

export const TEMPLATE_ENGINE_OPTIONS = [
  { value: 'DOCX', label: 'docx-template' },
  { value: 'JASPER', label: 'JasperReports' },
];

export const OUTPUT_FORMAT_OPTIONS = [
  { value: 'PDF', label: 'PDF' },
  { value: 'DOCX', label: 'DOCX' },
];

export const TRANSFORM_OPTIONS = [
  { value: 'UPPER', label: 'docType.transform.upper' },
  { value: 'NUMBER_TO_WORDS', label: 'docType.transform.numberToWords' },
  { value: 'NUMBER_TO_TEXT', label: 'docType.transform.quantityToWords' },
  { value: 'HTML', label: 'docType.transform.html' },
  { value: 'DATE_VI', label: 'docType.transform.dateVi' },
  { value: 'ROW_INDEX', label: 'docType.transform.rowIndex' },
  { value: 'OPTION_LABEL', label: 'docType.transform.optionLabel' },
];

/** Bấm vào ô trên lưới màn danh sách thì đi đâu (tab "Màn danh sách"). */
export const LIST_COL_CLICK_ACTION_OPTIONS = [
  { value: 'DOC_DETAIL', label: 'docType.clickAction.docDetail' },
  { value: 'PROCESS', label: 'docType.clickAction.process' },
  { value: 'REF_DOC', label: 'docType.clickAction.refDoc' },
  { value: 'CATALOG', label: 'docType.clickAction.catalog' },
  { value: 'TAB', label: 'docType.clickAction.tab' },
  { value: 'DOWNLOAD', label: 'docType.clickAction.download' },
  { value: 'URL', label: 'docType.clickAction.url' },
];

/** Đổi dạng trước khi điền vào trường (DOC_TYPE_LOOKUP_MAP.TRANSFORM). */
export const LOOKUP_MAP_TRANSFORM_OPTIONS = [
  { value: 'UPPER', label: 'docType.lookupTransform.upper' },
  { value: 'DATE_VI', label: 'docType.lookupTransform.dateVi' },
  { value: 'NUMBER', label: 'docType.lookupTransform.number' },
];

export const FILTER_OP_OPTIONS = [
  { value: 'EQ', label: 'docType.filterOp.eq' },
  { value: 'LIKE', label: 'docType.filterOp.like' },
  { value: 'BETWEEN', label: 'docType.filterOp.between' },
  { value: 'IN', label: 'docType.filterOp.in' },
];
