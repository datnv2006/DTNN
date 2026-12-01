/**
 * Tra cứu nhãn hiển thị của một lựa chọn (select/radio) theo `value` — dùng cho Detail View
 * (chế độ Xem) của các tab cấu hình chứng từ, nơi select bị thay bằng chữ đọc thuần thay vì
 * `<select disabled>`.
 *
 * Coi `value` là `null`/`undefined` như chuỗi rỗng để khớp option "— Không chọn —" (nhiều danh
 * sách lựa chọn của các tab khai value rỗng cho lựa chọn mặc định).
 */
export function findOption<T extends { value: unknown }>(
  options: readonly T[],
  value: unknown,
): T | undefined {
  return options.find((o) => o.value === value) ?? options.find((o) => o.value === (value ?? ''));
}

/** Hiển thị chuỗi thuần cho Detail View — rỗng/khoảng trắng/null/undefined thì hiện gạch ngang. */
export function displayText(value?: string | number | null): string {
  if (value === null || value === undefined) {
    return '—';
  }
  const str = String(value).trim();
  return str || '—';
}

/** Dịch sẵn tối thiểu (label ngày kiểu tri) */
export interface TranslateLike {
  instant(key: string): string;
}

/**
 * `cmm-select` đọc thẳng `item[optionLabel]`, KHÔNG tự áp pipe `| translate` — mảng option nào có
 * `label` là khoá dịch (đa số hằng số trong `doc-type.const.ts`) phải dịch sẵn trước khi đưa vào
 * `props.options`, nếu không select hiện nguyên khoá thô thay vì chữ tiếng Việt.
 */
export function translateOptions<T extends { value: unknown; label: string }>(
  translate: TranslateLike,
  options: readonly T[],
): { value: T['value']; label: string }[] {
  return options.map((o) => ({ value: o.value, label: translate.instant(o.label) }));
}
