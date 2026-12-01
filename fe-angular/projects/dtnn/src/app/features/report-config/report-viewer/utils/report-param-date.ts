import moment from 'moment';

/** Mẫu mặc định — khớp `ReportDateParamParser.DEFAULT_PATTERN` của report-service. */
export const REPORT_PARAM_DATE_PATTERN = 'dd/MM/yyyy';

/**
 * Đổi `Date` của ô lịch sang chuỗi theo `FORMAT` khai cho tham số (mẫu kiểu Java `dd/MM/yyyy`, `MM/yyyy`, `yyyy`).
 *
 * Backend đọc ngược bằng ĐÚNG mẫu đó (`ReportDateParamParser.parse(text, FORMAT)`). Gửi `toApiDate` (`YYYY-MM-DD`)
 * thì vỡ ở ký tự thứ 4 với mẫu `dd/MM/yyyy` — mọi báo cáo có ô ngày đều không xem/xuất/lập được (đo 07/10).
 */
export function formatReportParamDate(value: Date, javaPattern?: string | null): string {
  const pattern = javaPattern?.trim() || REPORT_PARAM_DATE_PATTERN;
  const momentPattern = pattern.replaceAll('y', 'Y').replaceAll('d', 'D');
  return moment(value).format(momentPattern);
}
