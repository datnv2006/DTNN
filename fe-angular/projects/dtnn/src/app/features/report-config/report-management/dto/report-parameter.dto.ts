/** Mirror `ReportParameterConfigDto` — ánh xạ tham số con → nguồn giá trị. */
export interface ReportParameterConfig {
  reportParameterConfigId?: number;
  code: string;
  /** 1 = giá trị cố định, 0 = lấy giá trị của tham số khác trong cùng báo cáo. */
  type: number;
  value?: string | null;
}

/**
 * Mirror `ReportParameterDto` — mỗi bản ghi là một ô trên lưới form động của màn Xem/Xuất.
 *
 * `positionX` = dòng, `positionY` = cột. Trùng vị trí thì backend tự đổi chỗ tham số cũ.
 */
export interface ReportParameter {
  reportParameterId: number;
  reportConfigId?: number | null;
  name: string;
  hiddenName: string;
  /** Kiểu dữ liệu: STRING / NUMBER / DATE / BOOLEAN. */
  type: string;
  /** Kiểu điều khiển: TEXT / SELECT / DATE / CHECKBOX / GRID. */
  elementType: string;
  defaultValue?: string | null;
  description?: string | null;
  reportApiId?: number | null;
  required?: number | null;
  format?: string | null;
  disable?: number | null;
  positionX?: number | null;
  positionY?: number | null;
  bindingValue?: string | null;
  bindingLabel?: string | null;
  columnsShow?: string | null;
  headersShow?: string | null;
  sizeColumnsShow?: string | null;
  hidden?: number | null;
  showLabel?: number | null;
  scriptOnChange?: string | null;
  listColOrder?: number | null;
  listColLabel?: string | null;
  /** `BOTH` / `SEARCH` / `CREATE` — xem `PARAM_USAGE`; `null` = `BOTH`. */
  paramUsage?: string | null;
  /** 1 = tham số Đơn vị của bản báo cáo (popup Lập báo cáo hiện chỉ đọc, lưu ORG_ID/ORG_NAME). */
  isOrgUnit?: number | null;
  status: number;
  paramConfigs?: ReportParameterConfig[];
}

export type ReportParameterRequest = Omit<ReportParameter, 'reportParameterId'> & {
  reportParameterId?: number;
};

/** Template biến thể (`ReportTemplateDto`). */
export interface ReportTemplate {
  reportTemplateId: number;
  reportConfigId?: number | null;
  name: string;
  scriptApply: string;
  templateObjectKey?: string | null;
  /** Chỉ có ở API chi tiết; danh sách luôn trả `null`. */
  designTemplate?: string | null;
  status: number;
}

export type ReportTemplateRequest = Omit<ReportTemplate, 'reportTemplateId' | 'templateObjectKey'> & {
  reportTemplateId?: number;
};
