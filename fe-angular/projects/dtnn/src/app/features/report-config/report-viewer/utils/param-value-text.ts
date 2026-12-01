/**
 * Giá trị tham số / ô của nguồn dữ liệu báo cáo thành chuỗi: null/undefined ⇒ `''`.
 * Kết quả trùng `String(value)` với kiểu nguyên thuỷ, Date và mảng các giá trị đó; object thường ra JSON thay vì
 * `[object Object]` (Sonar S6551).
 */
export function paramValueText(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  if (typeof value === 'string') {
    return value;
  }
  if (typeof value === 'number' || typeof value === 'boolean' || typeof value === 'bigint') {
    return String(value);
  }
  if (Array.isArray(value)) {
    // Như `String(array)`: phần tử nối bằng dấu phẩy, null/undefined thành rỗng.
    return value.map(paramValueText).join(',');
  }
  if (value instanceof Date) {
    return value.toString();
  }
  try {
    return JSON.stringify(value) ?? '';
  } catch {
    // Đối tượng vòng lặp / có BigInt: JSON.stringify ném lỗi — ra đúng chuỗi String() cũ cho object ('[object Object]').
    return Object.prototype.toString.call(value);
  }
}

/**
 * Hai giá trị tham số coi là như nhau khi ra cùng chuỗi `paramValueText` — `null`/`''` như nhau, Date so theo thời điểm
 * (khác object vẫn bằng), `5` với `'5'` như nhau (form giữ VALUE dạng chuỗi hay số tuỳ nguồn).
 */
export function sameParamValue(a: unknown, b: unknown): boolean {
  return paramValueText(a) === paramValueText(b);
}
