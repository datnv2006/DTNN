import { evaluateApplyWhen, FieldValues, isEmptyValue } from './document-field-dependency.util';

/**
 * "Lấy dữ liệu ngoài" của chứng từ động (DOC_TYPE_LOOKUP): nhập/đổi một trường kích hoạt thì gọi API
 * (`POST /business-minutes/lookup`) rồi điền các ô khác. Phần ở đây thuần dữ liệu — việc gọi API và ghi vào
 * FormControl do màn dựng form đảm nhiệm.
 */

/** Một cấu hình lấy dữ liệu ngoài trong response `/render` (không có mã điểm kết nối / JSON_PATH). */
export interface DocLookupConfig {
  triggerField: string;
  /** KEEP_SNAPSHOT | REFETCH | ASK — khi mở SỬA chứng từ đã lập. Thiếu = KEEP_SNAPSHOT. */
  onEditMode?: string | null;
  /** FILL_IF_EMPTY | OVERWRITE. Thiếu = FILL_IF_EMPTY. */
  fillMode?: string | null;
  /** Điều kiện áp dụng (APPLY_WHEN, vd `INSPECTION_KIND <> '0'`). Thiếu/trống = luôn chạy. */
  applyWhen?: string | null;
  status?: number | null;
}

/** Kết quả `POST /business-minutes/lookup`: FIELD_KEY → giá trị đã biến đổi (chưa áp fillMode). */
export interface DocLookupResult {
  triggerField: string;
  fillMode?: string | null;
  values: Record<string, unknown>;
}

/** Chờ người dùng gõ xong rồi mới gọi API — gõ từng ký tự không được bắn một request mỗi lần. */
export const LOOKUP_DEBOUNCE_MS = 600;

export const LOOKUP_ON_EDIT = { keepSnapshot: 'KEEP_SNAPSHOT', refetch: 'REFETCH', ask: 'ASK' } as const;

const FILL_OVERWRITE = 'OVERWRITE';

export function findLookupFor(
  lookups: readonly DocLookupConfig[] | null | undefined,
  triggerField: string,
): DocLookupConfig | undefined {
  return (lookups ?? []).find((l) => l.triggerField === triggerField && (l.status === undefined || l.status === null || l.status === 1));
}

/**
 * Lookup có đang áp dụng với giá trị form hiện tại không (APPLY_WHEN). Sai ⇒ không gọi API và không báo gì: vd Phiếu kiểm
 * tra chất lượng chỉ tra Tên hàng theo Lô khi Loại kiểm tra ≠ Trước khi nhập kho.
 */
export function isLookupApplicable(lookup: DocLookupConfig, values: FieldValues): boolean {
  return evaluateApplyWhen(lookup.applyWhen, values);
}

export function lookupEditMode(lookup: DocLookupConfig): string {
  return (lookup.onEditMode || LOOKUP_ON_EDIT.keepSnapshot).toUpperCase();
}

/**
 * Các ô sẽ được ghi: OVERWRITE ghi mọi ô có giá trị trả về; FILL_IF_EMPTY chỉ ghi ô đang trống.
 * `isAllowed` lọc ô không có trên form (khoá lạ / ô của lưới) và trường kích hoạt chính nó.
 */
export function planLookupFill(
  fillMode: string | null | undefined,
  incoming: Record<string, unknown>,
  current: FieldValues,
  isAllowed: (fieldKey: string) => boolean,
): Record<string, unknown> {
  const overwrite = (fillMode ?? '').toUpperCase() === FILL_OVERWRITE;
  const plan: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(incoming ?? {})) {
    if (isEmptyValue(value) || !isAllowed(key)) {
      continue;
    }
    if (overwrite || isEmptyValue(current[key])) {
      plan[key] = value;
    }
  }
  return plan;
}

/** `dd/MM/yyyy` (kết quả TRANSFORM = DATE_VI) → Date; sai dạng / ngày không có thật ⇒ null. */
export function parseVietnameseDate(value: unknown): Date | null {
  if (typeof value !== 'string') {
    return null;
  }
  const m = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(value.trim());
  if (!m) {
    return null;
  }
  const [day, month, year] = [Number(m[1]), Number(m[2]), Number(m[3])];
  const date = new Date(year, month - 1, day);
  const valid = date.getFullYear() === year && date.getMonth() === month - 1 && date.getDate() === day;
  return valid ? date : null;
}

/**
 * Giá trị API → giá trị FormControl theo widget của ô: ô ngày cần Date (đọc cả `dd/MM/yyyy` lẫn ISO, KHÔNG để
 * `new Date('05/03/2026')` hiểu thành tháng 5), ô số cần number. Không đổi được thì trả null để bỏ qua ô đó
 * thay vì ghi giá trị sai.
 */
export function toLookupControlValue(
  widgetUpper: string,
  dataType: string | null | undefined,
  value: unknown,
  isoToDate: (iso: unknown) => Date | null,
): unknown {
  if (widgetUpper === 'DATE') {
    return value instanceof Date ? value : (parseVietnameseDate(value) ?? isoToDate(value));
  }
  if (widgetUpper === 'NUMBER' || dataType === 'NUMBER') {
    const n = typeof value === 'number' ? value : Number(String(value).trim());
    return Number.isFinite(n) ? n : null;
  }
  if (typeof value === 'object' && value !== null) {
    return JSON.stringify(value);
  }
  return value;
}
