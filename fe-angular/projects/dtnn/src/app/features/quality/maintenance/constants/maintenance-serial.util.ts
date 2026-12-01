import type { QualityOption } from '../../shared/dto/quality-common.dto';

/**
 * Kiểu quản lý serial của hồ sơ bảo hành (`EQUIPMENT_MAINTENANCE.SERIAL_TYPE`) — mã trong Danh mục dùng chung
 * `SERIAL_TYPE` (bao-hanh-vt-tb.md dòng 82): 1 theo lô hàng · 2 theo thiết bị · 3 theo thiết bị và bộ phận.
 */
export const SERIAL_TYPE = { LOT: '1', DEVICE: '2', DEVICE_PARTS: '3' } as const;

/** Dự phòng nhúng 3 giá trị khi chưa nạp được danh mục `SERIAL_TYPE` (md: "Chưa nạp được danh mục → dự phòng nhúng"). */
export const SERIAL_TYPE_FALLBACK_OPTIONS: QualityOption<string>[] = [
  { value: SERIAL_TYPE.LOT, label: 'Quản lý serial theo lô hàng' },
  { value: SERIAL_TYPE.DEVICE, label: 'Quản lý serial theo thiết bị' },
  { value: SERIAL_TYPE.DEVICE_PARTS, label: 'Quản lý serial theo thiết bị và bộ phận' },
];

const SERIAL_TYPE_CODES: readonly string[] = Object.values(SERIAL_TYPE);

/**
 * Chỉ giữ mã 1 / 2 / 3 của danh mục (md: "lấy theo giá trị tham số 1, 2, 3"); danh mục không có mã nào hợp lệ thì dùng
 * dự phòng nhúng — để ô vẫn chọn được thay vì rỗng.
 */
export function pickSerialTypeOptions(options: QualityOption<string>[] | null | undefined): QualityOption<string>[] {
  const valid = (options ?? []).filter((option) => SERIAL_TYPE_CODES.includes(option.value));
  return valid.length ? valid : SERIAL_TYPE_FALLBACK_OPTIONS;
}

/** Tên kiểu serial để hiển thị ở chế độ Xem / panel; mã lạ hoặc trống → chuỗi rỗng. */
export function serialTypeLabel(options: QualityOption<string>[], value?: string | null): string {
  return options.find((option) => option.value === value)?.label ?? '';
}

/** Khóa i18n NHÃN ô serial: 1 → "Số serial lô"; 2, 3 → "Số serial tổng"; chưa chọn → "Số serial". */
export function serialNoLabelKey(serialType?: string | null): string {
  if (serialType === SERIAL_TYPE.LOT) {
    return 'qualityMaintenance.field.serialNoLot';
  }
  if (serialType === SERIAL_TYPE.DEVICE || serialType === SERIAL_TYPE.DEVICE_PARTS) {
    return 'qualityMaintenance.field.serialNoTotal';
  }
  return 'qualityMaintenance.field.serialNo';
}

/** Khóa i18n PLACEHOLDER ô serial = "Nhập " + nhãn viết thường (VD "Nhập số serial lô"). */
export function serialNoPlaceholderKey(serialType?: string | null): string {
  if (serialType === SERIAL_TYPE.LOT) {
    return 'qualityMaintenance.placeholder.serialNoLot';
  }
  if (serialType === SERIAL_TYPE.DEVICE || serialType === SERIAL_TYPE.DEVICE_PARTS) {
    return 'qualityMaintenance.placeholder.serialNoTotal';
  }
  return 'qualityMaintenance.placeholder.serialNo';
}

/** Một dòng trên bảng "Bộ phận thiết bị" của form. `key` chỉ để `@for` theo dõi dòng. */
export interface PartRow {
  key: string;
  partName: string;
  partSerialNo: string;
}

/** Dòng bộ phận gửi lên API — dòng bỏ trống cả 2 ô bị loại, text đã cắt khoảng trắng. */
export interface PartPayload {
  partName: string | null;
  partSerialNo: string;
}

const trimmed = (value?: string | null): string => (value ?? '').trim();

/** Các dòng có nhập ít nhất 1 ô (bao-hanh-vt-tb.md dòng 93: "dòng bỏ trống cả 2 ô được bỏ qua"). */
export function nonBlankParts(rows: PartRow[]): PartRow[] {
  return rows.filter((row) => trimmed(row.partName) || trimmed(row.partSerialNo));
}

export function toPartPayload(rows: PartRow[]): PartPayload[] {
  return nonBlankParts(rows).map((row) => ({
    partName: trimmed(row.partName) || null,
    partSerialNo: trimmed(row.partSerialNo),
  }));
}

/** Lỗi bảng Bộ phận: thiếu serial ở dòng STT n (STT theo vị trí người dùng đang thấy) hoặc serial trùng. */
export type PartProblem =
  | { kind: 'serialRequired'; row: number }
  | { kind: 'duplicate'; serials: string[] };

/**
 * Kiểm bảng Bộ phận theo thứ tự md (dòng 119 → 120): dòng có nhập mà thiếu Số serial bộ phận (báo dòng đầu tiên);
 * rồi serial trùng nhau — KHÔNG phân biệt hoa thường, trả các serial trùng theo thứ tự xuất hiện đầu tiên.
 */
export function findPartProblem(rows: PartRow[]): PartProblem | null {
  const seen = new Map<string, string>();
  const duplicated: string[] = [];
  for (let index = 0; index < rows.length; index++) {
    const name = trimmed(rows[index].partName);
    const serial = trimmed(rows[index].partSerialNo);
    if (!name && !serial) {
      continue;
    }
    if (!serial) {
      return { kind: 'serialRequired', row: index + 1 };
    }
  }
  for (const row of nonBlankParts(rows)) {
    const serial = trimmed(row.partSerialNo);
    const key = serial.toLocaleUpperCase('vi');
    const first = seen.get(key);
    if (first === undefined) {
      seen.set(key, serial);
    } else if (!duplicated.includes(first)) {
      duplicated.push(first);
    }
  }
  return duplicated.length ? { kind: 'duplicate', serials: duplicated } : null;
}

/** Số lượng theo lô hợp lệ khi trống hoặc là số nguyên > 0 (md dòng 84). */
export function isValidLotQty(value: unknown): boolean {
  if (value === null || value === undefined || `${value}`.trim() === '') {
    return true;
  }
  const quantity = Number(value);
  return Number.isInteger(quantity) && quantity > 0;
}
