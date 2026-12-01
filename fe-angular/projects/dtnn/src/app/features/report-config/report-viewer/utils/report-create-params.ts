import { isCreateUsage } from '../../report-management/constants/report-management.const';
import { ReportParameter } from '../../report-management/dto/report-parameter.dto';
import { ParamOptionRow } from '../dto/report-viewer.dto';
import { paramValueText } from './param-value-text';

/**
 * Chia tham số giữa bộ lọc *Tìm kiếm* và popup *Lập báo cáo* theo cấu hình tường minh trên từng tham số
 * (`REPORT_PARAMETER.PARAM_USAGE` + `IS_ORG_UNIT`, hanx chốt 08/10). Trước đó đoán theo TÊN tham số — tên không
 * thống nhất giữa các báo cáo (`p_OrgUnitId` · `orgUnitId` · `P_DON_VI`) nên trượt.
 */

/** Tham số Đơn vị của bản báo cáo. */
export const isOrgParam = (param: ReportParameter): boolean => param.isOrgUnit === 1;

/**
 * Ô nhập được trong popup Lập báo cáo — kể cả Đơn vị: là combobox chọn được, mặc định = giá trị đang chọn ở bộ lọc
 * màn chính (hanx 08/10; trước đó hiện chỉ đọc theo prototype). Bỏ `ORACLE_REF_CURSOR`: chỗ nhận cursor của mẫu
 * `{call}`, không phải ô người dùng nhập (khai bắt buộc là popup không bao giờ qua được).
 */
export const isCreateParam = (param: ReportParameter): boolean =>
  param.hidden !== 1 &&
  isCreateUsage(param.paramUsage) &&
  param.hiddenName.replace(/[^a-zA-Z0-9]/g, '').toLowerCase() !== 'oraclerefcursor';

/**
 * Body gửi khi Lập báo cáo: tham số chỉ của bộ lọc Tìm kiếm (`PARAM_USAGE = SEARCH` — Cấp đơn vị, Trạng thái, các ô
 * "Xuất dữ liệu …") gửi `null`, không mang giá trị đang chọn ở màn chính sang. Chúng không phải điều kiện lập báo cáo:
 * mẫu/thủ tục tự tổng hợp theo cấp của Đơn vị (MD chung 3.4), và bản lưu không giữ điều kiện lọc lạc vào `PARAM_JSON`.
 */
export const createRequestParams = (
  params: ReportParameter[],
  values: Record<string, unknown>,
): Record<string, unknown> => {
  const result = { ...values };
  for (const param of params) {
    if (!isCreateUsage(param.paramUsage)) {
      result[param.hiddenName] = null;
    }
  }
  return result;
};

/** Nhãn của giá trị đang chọn, tra theo `bindingValue` / `bindingLabel` của nguồn option. */
export const optionLabel = (param: ReportParameter | null, value: unknown, rows: ParamOptionRow[] = []): string => {
  if (!param) {
    return '';
  }
  const valueKey = param.bindingValue || Object.keys(rows[0] ?? {})[0];
  const labelKey = param.bindingLabel || valueKey;
  const row = rows.find((item) => valueKey && String(item[valueKey]) === String(value));
  const label = row && labelKey ? row[labelKey] : value;
  return paramValueText(label).trim();
};
