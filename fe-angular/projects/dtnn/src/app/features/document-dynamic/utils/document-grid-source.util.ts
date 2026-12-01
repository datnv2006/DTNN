import { scalarText } from '@utils/scalar-text';
import { isEmptyValue } from './document-field-dependency.util';

type GridRow = Record<string, unknown>;

/** Giá trị ô → chuỗi: null/undefined là rỗng, object được JSON hoá thay vì "[object Object]". */
function toCellText(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  if (Array.isArray(value)) {
    return value.join(',');
  }
  return typeof value === 'object' ? JSON.stringify(value) : scalarText(value);
}

/**
 * Dòng backend trả (`POST /business-minutes/grid-rows`, khoá = FIELD_KEY cột lưới) → dòng của lưới:
 * mọi cột của lưới đều có mặt (rỗng nếu nguồn không cấp), khoá lạ bị bỏ, giá trị luôn là chuỗi.
 * Dòng không có giá trị nào bị loại; `maxRows` > 0 thì cắt bớt.
 */
export function toGridSourceRows(
  colKeys: readonly string[],
  sourceRows: readonly GridRow[] | null | undefined,
  maxRows?: number | null,
): Record<string, string>[] {
  const rows: Record<string, string>[] = [];
  for (const source of sourceRows ?? []) {
    const byUpper = new Map(Object.entries(source ?? {}).map(([k, v]) => [k.toUpperCase(), v] as const));
    const row: Record<string, string> = {};
    for (const key of colKeys) {
      const value = byUpper.get(key.toUpperCase());
      row[key] = toCellText(value);
    }
    if (Object.values(row).some((v) => v !== '')) {
      rows.push(row);
    }
  }
  return maxRows && maxRows > 0 ? rows.slice(0, maxRows) : rows;
}

/** Lưới đang có ít nhất một ô mang giá trị. */
export function gridHasData(rows: readonly GridRow[] | null | undefined): boolean {
  return (rows ?? []).some((row) => Object.values(row).some((v) => !isEmptyValue(v)));
}

/**
 * Thay dòng sẽ làm mất giá trị người dùng đã nhập? Cột do nguồn cấp (có giá trị ở ít nhất một dòng mới) bị
 * sinh lại nên không tính; còn lại — vd Số lượng thực nhập, Thời gian nhập — là dữ liệu người dùng.
 */
export function replacingLosesUserData(
  existingRows: readonly GridRow[] | null | undefined,
  newRows: readonly Record<string, string>[],
): boolean {
  const provided = new Set<string>();
  for (const row of newRows) {
    for (const [key, value] of Object.entries(row)) {
      if (value !== '') {
        provided.add(key);
      }
    }
  }
  return (existingRows ?? []).some((row) =>
    Object.entries(row).some(([key, value]) => !(provided.has(key) || isEmptyValue(value))),
  );
}
