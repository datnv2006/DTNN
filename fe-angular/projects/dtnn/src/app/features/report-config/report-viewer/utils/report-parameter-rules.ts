import { ReportParameter } from '../../report-management/dto/report-parameter.dto';
import { fromApiDate } from '@utils/format-date';
import { formatPeriodTime } from './report-instance-text';
import { paramValueText } from './param-value-text';

export interface ReportParameterRules {
  reportParamRules?: number;
  requiredOnCreate?: boolean;
  requiredOnExport?: boolean;
  rejectAllOnCreate?: boolean;
  rejectAllOnExport?: boolean;
  requiredMessage?: string;
  maxLength?: number;
  maxToday?: boolean;
  allowedValues?: string[];
  emptyLabel?: string;
  treeSearchIgnoreAccents?: boolean;
  periodParam?: string;
  defaultExpr?: 'NEXT_MONTH' | 'PREVIOUS_YEAR' | 'PREVIOUS_PERIOD';
  exclusiveWith?: string[];
  disableWhenAny?: string[];
  /** Ô Cấp đơn vị: tên tham số Đơn vị; đang check một trong `disableWhenAny` thì tự lấy cấp của Đơn vị (`levelOnExport`). */
  levelOf?: string;
  reportView?: ReportViewPolicy;
}

/**
 * Hành vi riêng của một báo cáo, khai trong `reportView` của luật tham số. Các cờ sau `sourceParams` mặc định tắt
 * để báo cáo đang chạy không đổi giao diện: `cancel` = có Hủy bản Đã duyệt, `performerColumns` = cột Người thực hiện /
 * Chức vụ / Lý do theo Bảng T2, `delete: false` = ẩn Xóa bản Dự thảo.
 */
export interface ReportViewPolicy {
  viewOnly?: boolean;
  minimumCreateLevel?: string;
  /** Câu báo khi đơn vị dưới `minimumCreateLevel` bấm Lập (backend dùng cùng câu cho E-15). */
  minimumCreateMessage?: string;
  /** true = đơn vị dưới `minimumCreateLevel` bấm Lập thì hiện popup Thông báo (xét cả đơn vị người dùng); mặc định tắt. */
  createNotice?: boolean;
  sourceParams?: string[];
  cancel?: boolean;
  performerColumns?: boolean;
  delete?: boolean;
}

/** Thứ bậc cấp kho từ thấp lên cao, dùng so với `minimumCreateLevel`. */
const WAREHOUSE_LEVEL_RANK: Record<string, number> = { BUILDING: 1, SITE: 2, BRANCH: 3, DEPT: 4 };

/** Đơn vị ở `level` có được Lập báo cáo không; cấp không rõ thì để backend quyết định (vẫn chặn ở server). */
export function canCreateAtLevel(policy: ReportViewPolicy, level: string | null | undefined): boolean {
  const minimum = WAREHOUSE_LEVEL_RANK[String(policy.minimumCreateLevel ?? '').toUpperCase()];
  const current = WAREHOUSE_LEVEL_RANK[String(level ?? '').toUpperCase()];
  return !minimum || !current || current >= minimum;
}

/**
 * Báo cáo bật `createNotice`: Lập được khi cả đơn vị của người dùng lẫn Đơn vị đang chọn đều đạt `minimumCreateLevel`
 * (AC-075). Báo cáo không bật ⇒ luôn true để giữ luồng Lập cũ (toast khi Đơn vị chọn là Kho).
 */
export function canCreateForUnits(policy: ReportViewPolicy, userLevel: string | null | undefined,
                                  selectedLevel: string | null | undefined): boolean {
  return !policy.createNotice || (canCreateAtLevel(policy, userLevel) && canCreateAtLevel(policy, selectedLevel));
}

/**
 * Ô Cấp đơn vị (luật `levelOf`) khi đang check checkbox nguồn: "Tất cả", cấp cao hơn Đơn vị hoặc vừa đổi Đơn vị thì
 * lấy cấp của Đơn vị (MD chung "Quy tắc khi check…"); cấp đã chọn từ Đơn vị trở xuống thì giữ nguyên (BA riêng).
 * Trả `undefined` = không đổi; cấp của Đơn vị không rõ thì cũng không đổi.
 */
export function levelOnExport(current: unknown, unitLevel: string | null | undefined,
                              unitChanged: boolean): string | undefined {
  const unitRank = WAREHOUSE_LEVEL_RANK[String(unitLevel ?? '').toUpperCase()];
  if (!unitRank) { return undefined; }
  const currentRank = WAREHOUSE_LEVEL_RANK[String(current ?? '').toUpperCase()];
  return unitChanged || !currentRank || currentRank > unitRank ? String(unitLevel).toUpperCase() : undefined;
}

export function parameterRules(param: ReportParameter): ReportParameterRules {
  try {
    const value = JSON.parse(param.scriptOnChange || '{}') as ReportParameterRules;
    return value?.reportParamRules === 1 ? value : {};
  } catch { return {}; }
}

export const checkedSource = (value: unknown): boolean =>
  value === true || ['1', 'TRUE', 'SYSTEM', 'SIGNED'].includes(String(value).toUpperCase());

export function reportViewPolicy(params: ReportParameter[]): ReportViewPolicy {
  return params.map(parameterRules).find((r) => !!r.reportView)?.reportView ?? {};
}

export function parameterDefault(param: ReportParameter, values: Record<string, unknown>, now = new Date()): Date | undefined {
  const rule = parameterRules(param);
  if (rule.defaultExpr === 'NEXT_MONTH') { return new Date(now.getFullYear(), now.getMonth() + 1, 1); }
  if (rule.defaultExpr === 'PREVIOUS_YEAR') { return new Date(now.getFullYear() - 1, 0, 1); }
  if (rule.defaultExpr === 'PREVIOUS_PERIOD') {
    const period = paramValueText(values[rule.periodParam || ''] ?? 'ALL');
    if (period === 'Q') { return new Date(now.getFullYear(), Math.floor(now.getMonth() / 3) * 3 - 3, 1); }
    if (period === 'T') { return new Date(now.getFullYear(), now.getMonth() - 1, 1); }
  }
  return undefined;
}

export function validateParameterRules(params: ReportParameter[], values: Record<string, unknown>, mode: 'create' | 'export'): string | null {
  for (const param of params) {
    const message = validateParameterRule(param, values[param.hiddenName], mode);
    if (message) {
      return message;
    }
  }
  return null;
}

function validateParameterRule(param: ReportParameter, value: unknown, mode: 'create' | 'export'): string | null {
  const rule = parameterRules(param);
  const text = paramValueText(value).trim();
  const required = mode === 'create' ? rule.requiredOnCreate : rule.requiredOnExport;
  const rejectAll = mode === 'create' ? rule.rejectAllOnCreate : rule.rejectAllOnExport;
  if (required && (!text || rejectAll && text.toUpperCase() === 'ALL')) {
    return rule.requiredMessage || `Vui lòng nhập ${param.name}.`;
  }
  if (rule.maxLength && Array.from(text).length > rule.maxLength) {
    return `${param.name} không được quá ${rule.maxLength} ký tự.`;
  }
  if (text && rule.allowedValues && !rule.allowedValues.some((v) => v.toUpperCase() === text.toUpperCase())) {
    return `${param.name} không hợp lệ.`;
  }
  return rule.maxToday && text ? validateDecisionDate(param.name, value, text) : null;
}

function validateDecisionDate(name: string, value: unknown, text: string): string | null {
  const date = value instanceof Date ? value : fromApiDate(text);
  if (!date || Number.isNaN(date.getTime())) {
    return `${name} không hợp lệ (định dạng dd/MM/yyyy).`;
  }
  const today = new Date(); today.setHours(0, 0, 0, 0);
  const selected = new Date(date); selected.setHours(0, 0, 0, 0);
  if (selected > today) {
    return `${name} không được lớn hơn ngày hiện tại.`;
  }
  return null;
}

/** List values use the same configured date/year/period display as the form. */
export function parameterListText(param: ReportParameter, values: Record<string, unknown>): string {
  const value = values[param.hiddenName];
  if (value == null || value === '') { return '-'; }
  if (param.elementType === 'YearPicker') { return formatPeriodTime('N', paramValueText(value)); }
  if (param.elementType === 'MonthPicker') { return formatPeriodTime(paramValueText(values['p_CHUKYBC'] || 'T'), paramValueText(value)); }
  if (param.type === 'Date') { return formatPeriodTime('D', paramValueText(value)); }
  if (param.hiddenName === 'p_CHUKYBC') { return ({ T: 'Tháng', Q: 'Quý', N: 'Năm' } as Record<string, string>)[paramValueText(value)] || paramValueText(value); }
  return paramValueText(value);
}
