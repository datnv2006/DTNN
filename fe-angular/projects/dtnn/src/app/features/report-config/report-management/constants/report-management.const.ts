export const REPORT_CONFIG_REQUEST_ID = {
  SEARCH: 'REPORT_CONFIG_SEARCH',
  DETAIL: 'REPORT_CONFIG_DETAIL',
  TEMPLATE: 'REPORT_CONFIG_TEMPLATE',
  CREATE: 'REPORT_CONFIG_CREATE',
  UPDATE: 'REPORT_CONFIG_UPDATE',
  DELETE: 'REPORT_CONFIG_DELETE',
  OPTIONS: 'REPORT_CONFIG_OPTIONS',
  HISTORY: 'REPORT_CONFIG_HISTORY',
} as const;

export const REPORT_TEMPLATE_REQUEST_ID = {
  BY_REPORT: 'REPORT_TEMPLATE_BY_REPORT',
  TEMPLATE: 'REPORT_TEMPLATE_CONTENT',
  CREATE: 'REPORT_TEMPLATE_CREATE',
  UPDATE: 'REPORT_TEMPLATE_UPDATE',
  DELETE: 'REPORT_TEMPLATE_DELETE',
} as const;

export const REPORT_PARAMETER_REQUEST_ID = {
  BY_REPORT: 'REPORT_PARAMETER_BY_REPORT',
  DETAIL: 'REPORT_PARAMETER_DETAIL',
  CREATE: 'REPORT_PARAMETER_CREATE',
  UPDATE: 'REPORT_PARAMETER_UPDATE',
  DELETE: 'REPORT_PARAMETER_DELETE',
  CHECK_POSITION: 'REPORT_PARAMETER_CHECK_POSITION',
  REFRESH_BY_OPTIONS: 'REPORT_PARAMETER_REFRESH_BY_OPTIONS',
} as const;

export const REPORT_CONFIG_DEFAULT_SORT = {
  sortField: 'reportConfigId',
  sortDirection: 'DESC',
} as const;

/** Độ dài theo ĐÚNG cột DB (`database-design.md` §4·G). */
export const REPORT_CONFIG_MAX_LENGTH = {
  CODE: 50,
  NAME: 250,
  DESCRIPTION: 500,
  SCRIPT: 4000,
  LABEL_WIDTH: 50,
} as const;

export const REPORT_PARAMETER_MAX_LENGTH = {
  NAME: 250,
  HIDDEN_NAME: 50,
  TYPE: 50,
  ELEMENT_TYPE: 50,
  DEFAULT_VALUE: 250,
  DESCRIPTION: 500,
  FORMAT: 50,
  BINDING: 100,
  COLUMNS_SHOW: 250,
  HEADERS_SHOW: 500,
  SIZE_COLUMNS_SHOW: 250,
  SCRIPT: 4000,
} as const;

export const REPORT_TEMPLATE_MAX_LENGTH = {
  NAME: 250,
  SCRIPT_APPLY: 4000,
} as const;

/**
 * Kiểu dữ liệu tham số — giá trị lưu THẲNG vào cột `TYPE`.
 *
 * <p><b>Không được đổi chữ.</b> `ReportExecutionService.convertValue` của backend switch đúng
 * trên 4 chuỗi này để ép kiểu trước khi đưa vào Jasper; ghi sai (vd `STRING`, `NUMBER`) thì
 * tham số số/ngày đi xuống dạng chuỗi thô và fill báo cáo lỗi.</p>
 *
 * <p>Đây là mã kỹ thuật, không phải chữ hiển thị cho người dùng nên để nguyên, không qua i18n —
 * giống bản gốc.</p>
 */
export const PARAM_DATA_TYPES = ['String', 'Long', 'Double', 'Date', 'Boolean'] as const;

export type ParamDataType = (typeof PARAM_DATA_TYPES)[number];

/**
 * Kiểu điều khiển trên form động — giá trị lưu vào cột `ELEMENT_TYPE`.
 *
 * <p>`JrxmlParameterParser` tự sinh `Textbox` / `DatePicker` khi parse `.jrxml`, nên FE phải
 * hiểu đúng bộ chữ này.</p>
 */
export const PARAM_ELEMENT_TYPE = {
  TEXTBOX: 'Textbox',
  TEXTAREA: 'Textarea',
  SELECTBOX: 'Selectbox',
  MULTI_SELECT: 'MultiSelect',
  DATE_PICKER: 'DatePicker',
  MONTH_PICKER: 'MonthPicker',
  YEAR_PICKER: 'YearPicker',
  CHECKBOX: 'Checkbox',
  RADIO_BUTTON: 'RadioButton',
  /** Chọn 1 nút trong cây; nguồn dữ liệu trả cột PARENT_VALUE trỏ giá trị nút cha (vd Đơn vị). */
  TREE_SELECT: 'TreeSelect',
} as const;

export const PARAM_ELEMENT_TYPES = Object.values(PARAM_ELEMENT_TYPE);

export type ParamElementType = (typeof PARAM_ELEMENT_TYPES)[number];

/** Control lấy option từ nguồn API — bật dropdown "Nguồn dữ liệu" ở màn cấu hình. */
export const API_ELEMENT_TYPES: string[] = [
  PARAM_ELEMENT_TYPE.SELECTBOX,
  PARAM_ELEMENT_TYPE.MULTI_SELECT,
  PARAM_ELEMENT_TYPE.RADIO_BUTTON,
  PARAM_ELEMENT_TYPE.TREE_SELECT,
];

/** Control chọn NHIỀU giá trị — giá trị gửi lên là mảng. */
export const MULTI_ELEMENT_TYPES: string[] = [PARAM_ELEMENT_TYPE.MULTI_SELECT];

/** Control ngày — cần format và đổi kiểu ở biên (Rule §11.2). */
export const DATE_ELEMENT_TYPES: string[] = [
  PARAM_ELEMENT_TYPE.DATE_PICKER,
  PARAM_ELEMENT_TYPE.MONTH_PICKER,
  // Thiếu YearPicker ⇒ giá trị lọt xuống API dạng ISO ("2025-12-31T17:00:00.000Z" — lệch cả năm vì UTC)
  // thay vì chuỗi theo FORMAT của tham số.
  PARAM_ELEMENT_TYPE.YEAR_PICKER,
];

export const isApiElementType = (elementType?: string | null): boolean =>
  !!elementType && API_ELEMENT_TYPES.includes(elementType);

export const isDateElementType = (elementType?: string | null): boolean =>
  !!elementType && DATE_ELEMENT_TYPES.includes(elementType);

export const isMultiElementType = (elementType?: string | null): boolean =>
  !!elementType && MULTI_ELEMENT_TYPES.includes(elementType);

/** Giới hạn ô trên lưới form: dòng 1-20, cột 1-5. */
export const POSITION_ROW = { MIN: 1, MAX: 20 } as const;
export const POSITION_COL = { MIN: 1, MAX: 4 } as const;

/** Loại cấu hình nguồn giá trị của tham số (`REPORT_PARAMETER_CONFIG.TYPE`). */
export const PARAM_CONFIG_TYPE = {
  /** Lấy giá trị của tham số khác trong cùng báo cáo. */
  FROM_PARAM: 0,
  /** Giá trị cố định. */
  FIXED: 1,
} as const;

export const PARAM_CONFIG_TYPE_OPTION_KEYS = [
  { labelKey: 'reportParameter.configType.fromParam', value: PARAM_CONFIG_TYPE.FROM_PARAM },
  { labelKey: 'reportParameter.configType.fixed', value: PARAM_CONFIG_TYPE.FIXED },
];

/**
 * Tham số dùng ở form nào trên màn Xem/Xuất (`REPORT_PARAMETER.PARAM_USAGE`): bộ lọc *Tìm kiếm*, popup
 * *Lập báo cáo*, hay cả hai. `null` (dữ liệu cũ) = `BOTH`.
 */
export const PARAM_USAGE = {
  BOTH: 'BOTH',
  SEARCH: 'SEARCH',
  CREATE: 'CREATE',
} as const;

export const PARAM_USAGE_OPTION_KEYS = [
  { labelKey: 'reportParameter.usage.both', value: PARAM_USAGE.BOTH },
  { labelKey: 'reportParameter.usage.search', value: PARAM_USAGE.SEARCH },
  { labelKey: 'reportParameter.usage.create', value: PARAM_USAGE.CREATE },
];

/** Hiện ở bộ lọc Tìm kiếm của màn Xem/Xuất. */
export const isSearchUsage = (usage?: string | null): boolean => (usage || PARAM_USAGE.BOTH) !== PARAM_USAGE.CREATE;

/** Hiện ở popup Lập báo cáo. */
export const isCreateUsage = (usage?: string | null): boolean => (usage || PARAM_USAGE.BOTH) !== PARAM_USAGE.SEARCH;

/** Phần mở rộng chấp nhận khi tải file template lên. */
export const JRXML_FILE_ACCEPT = '.jrxml,application/xml,text/xml';
