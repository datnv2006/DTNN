import { SelectOption } from '../dto/report-shared.dto';

/**
 * Hằng dùng chung cho các bảng trong cấu hình báo cáo.
 *
 * Phân trang mặc định **10**, tuỳ chọn **10 / 20 / 50**.
 * Nhân bản đúng bộ này, đừng tự chế bộ khác cho từng màn.
 */
export const REPORT_DEFAULT_PAGE_SIZE = 10;

export const REPORT_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

/** Trạng thái bản ghi: 1 = hiệu lực, 0 = hết hiệu lực (cột STATUS NUMBER(1) của mọi bảng REPORT_*). */
export const REPORT_STATUS = {
  ACTIVE: 1,
  INACTIVE: 0,
} as const;

/** Option trạng thái cho ô lọc / ô chọn — nhãn qua i18n, không hardcode chữ. */
export const REPORT_STATUS_OPTION_KEYS: { labelKey: string; value: number }[] = [
  { labelKey: 'common.active', value: REPORT_STATUS.ACTIVE },
  { labelKey: 'common.inactive', value: REPORT_STATUS.INACTIVE },
];

const stripVietnameseDiacritics = (value: string): string =>
  value.replace(/[đĐ]/g, 'D').normalize('NFD').replace(/[\u0300-\u036f]/g, '');

/** Chuẩn hóa mã cấu hình: chỉ giữ chữ Latin in hoa, số, dấu gạch chéo, gạch dưới và gạch ngang. */
export const normalizeReportCode = (value: string): string =>
  stripVietnameseDiacritics(value).toUpperCase().replace(/[^A-Z0-9/_-]/g, '');

/** Ký tự được phép lưu trong mã cấu hình; chữ thường sẽ được chuẩn hóa thành chữ hoa khi lưu. */
export const REPORT_CODE_PATTERN = /^[A-Za-z0-9/_-]+$/;

/** Giữ nguyên ký tự chưa hợp lệ để người dùng nhìn thấy và sửa, chỉ chuẩn hóa chữ hoa khi nhập. */
export const handleReportCodeTyping = (event: Event, setValue: (value: string) => void): void => {
  if (event instanceof InputEvent && event.isComposing) {
    return;
  }
  const input = event.target as HTMLInputElement;
  const value = input.value.toUpperCase();
  if (value === input.value) {
    return;
  }
  const cursor = input.selectionStart ?? value.length;
  input.value = value;
  setValue(value);
  input.setSelectionRange(cursor, cursor);
};

/** Chuẩn hóa khoảng trắng trong ô lọc khi nhập và giữ nguyên vị trí con trỏ. */
export const handleReportSearchInput = (event: Event, setValue: (value: string) => void): void => {
  if (event instanceof InputEvent && event.isComposing) {
    return;
  }
  const input = event.target;
  if (!(input instanceof HTMLInputElement)) {
    return;
  }

  const value = input.value;
  const normalize = (text: string): string => text.trimStart().replace(/\s{2,}/g, ' ');
  const normalizedValue = normalize(value);
  if (normalizedValue === value) {
    return;
  }

  const selectionStart = input.selectionStart ?? value.length;
  const selectionEnd = input.selectionEnd ?? selectionStart;
  input.value = normalizedValue;
  setValue(normalizedValue);
  input.setSelectionRange(normalize(value.slice(0, selectionStart)).length, normalize(value.slice(0, selectionEnd)).length);
};

/** Tên tham số dùng làm định danh kỹ thuật: không cho phép dấu phân cách ngoài gạch dưới. */
export const normalizeReportParameterName = (value: string): string =>
  stripVietnameseDiacritics(value).toUpperCase().replace(/[^A-Z0-9_]/g, '');

/** Chuẩn hóa nội dung và vị trí con trỏ để các form mã có cùng hành vi khi nhập/dán. */
export const normalizeReportCodeInput = (
  value: string,
  cursor: number,
  normalize: (input: string) => string = normalizeReportCode,
): { value: string; cursor: number } => ({
  value: normalize(value),
  cursor: normalize(value.slice(0, cursor)).length,
});

/** Chuẩn hóa đầu vào mã và giữ vị trí con trỏ. */
export const handleReportCodeInput = (
  event: Event,
  setValue: (value: string) => void,
  normalize: (input: string) => string = normalizeReportCode,
): void => {
  if (event instanceof InputEvent && event.isComposing) {
    return;
  }
  const input = event.target as HTMLInputElement;
  const result = normalizeReportCodeInput(input.value, input.selectionStart ?? input.value.length, normalize);
  if (result.value === input.value) {
    return;
  }
  setValue(result.value);
  input.setSelectionRange(result.cursor, result.cursor);
};

/**
 * Mã chức năng để kiểm quyền (`*cdtnnHasPermission`).
 * Khớp `STATIC_FUNCTIONS` của `ReportFunctionController` bên backend — đổi một bên phải đổi bên kia.
 *
 * ⚠️ `VIEWER` và `EXPORT_HISTORY` khai ở đây để khớp backend nhưng FE **không** dùng để gác:
 * - Màn Xem/Xuất gác theo **mã từng báo cáo** (`report.code`), không theo `REPORT_VIEWER` — mỗi
 *   báo cáo là một chức năng riêng, backend cũng chặn theo mã đó. Xem
 *   `report-viewer.component.html`.
 * - Màn Lịch sử báo cáo chưa gác gì.
 *
 * Chỉ 4 màn quản trị (`CONNECTION`/`API_CONFIG`/`GROUP`/`MANAGEMENT`) thật sự dùng hằng này.
 */
export const REPORT_FUNCTION_CODE = {
  CONNECTION: 'REPORT_CONNECTION',
  API_CONFIG: 'REPORT_API_CONFIG',
  GROUP: 'REPORT_GROUP',
  MANAGEMENT: 'REPORT_MANAGEMENT',
  VIEWER: 'REPORT_VIEWER',
  EXPORT_HISTORY: 'REPORT_EXPORT_HISTORY',
} as const;

/** Định dạng xuất báo cáo backend hỗ trợ (khớp enum `ExportFormat`). */
export const EXPORT_FORMATS = ['pdf', 'xlsx', 'xls', 'docx', 'csv'] as const;

export type ExportFormat = (typeof EXPORT_FORMATS)[number];

/** Dựng option trạng thái đã dịch — gọi trong component (cần `TranslateService`). */
export const buildStatusOptions = (translate: (key: string) => string): SelectOption[] =>
  REPORT_STATUS_OPTION_KEYS.map((item) => ({ label: translate(item.labelKey), value: item.value }));
