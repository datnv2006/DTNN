/**
 * Lưới có nguồn (DOC_TYPE_GRID.SOURCE_KIND = 'SQL'): backend sinh sẵn các dòng của lưới từ câu SQL cấu hình
 * (`POST /business-minutes/grid-rows`) — vd mỗi mặt hàng của hợp đồng một dòng, 3 nội dung kiểm tra mặc định,
 * mỗi ngăn kho đã tick một dòng.
 *
 * `/render` trả cho mỗi lưới `sourceKind` + `sourceParams` (FIELD_KEY các ô cha đầu form; rỗng = sinh 1 lần lúc
 * Thêm mới). Lưới không phải `SQL` (MANUAL, STOCK, trống) giữ nguyên hành vi nhập tay.
 */

import { toApiDate } from '@utils/format-date';

export const GRID_SOURCE_KIND_SQL = 'SQL';

export interface SourceGridDef {
  gridKey: string;
  sourceKind?: string | null;
  sourceParams?: string[] | null;
  cols?: ReadonlyArray<{ fieldKey: string; widget?: string | null }> | null;
}

/**
 * Cột người dùng tự nhập (nguồn chỉ điền GỢI Ý, vd Khối lượng theo sức chứa) — không dùng để nhận diện dòng khi sinh
 * lại, nếu không giá trị đã sửa tay sẽ bị đè (BBBGK: "giữ giá trị đã sửa theo nhãn").
 */
const FREE_ENTRY_WIDGETS = new Set(['INPUT', 'NUMBER', 'DATE', 'TEXTAREA']);

export type GridRow = Record<string, unknown>;

export function isSqlSourceGrid(g: SourceGridDef | null | undefined): boolean {
  return !!g && (g.sourceKind ?? '').trim().toUpperCase() === GRID_SOURCE_KIND_SQL;
}

/** FIELD_KEY các ô cha của lưới có nguồn (đã bỏ trống/trùng). */
export function gridSourceParams(g: SourceGridDef): string[] {
  const keys = (g.sourceParams ?? []).map((k) => (k ?? '').trim()).filter((k) => k.length > 0);
  return [...new Set(keys)];
}

/**
 * Giá trị ô → chuỗi: null/undefined ⇒ `''`, mảng nối bằng dấu phẩy, Date theo `Date#toString`, object khác ⇒
 * "[object Object]" — đúng kết quả `String(v ?? '')` trước đây, viết tường minh để object không bị ép chuỗi ngầm.
 */
function cellText(v: unknown): string {
  if (v === null || v === undefined) {
    return '';
  }
  if (Array.isArray(v)) {
    return v.join(',');
  }
  if (typeof v === 'string') {
    return v;
  }
  if (typeof v === 'number' || typeof v === 'boolean' || typeof v === 'bigint') {
    return String(v);
  }
  if (v instanceof Date) {
    return v.toString();
  }
  return Object.prototype.toString.call(v);
}

/**
 * Tham số gửi `grid-rows`: chỉ coi là thiếu (trả `null`) khi MỌI ô cha đều trống; ô cha trống còn lại gửi `''` để
 * câu SQL tự xử lý — vd BBBGK tick Ngăn mà chưa chọn Lô vẫn sinh dòng theo ngăn. Chọn nhiều ⇒ nối bằng dấu phẩy.
 * Ô ngày gửi `yyyy-MM-dd` như danh sách chọn (`buildDependencyParams`): `Date#toString` thì nguồn SQL không đọc được
 * `:DOC_DATE` (BBKK Kết quả kiểm kê ra rỗng).
 */
export function buildSourceParams(keys: string[], values: Record<string, unknown>): Record<string, string> | null {
  const params: Record<string, string> = {};
  for (const key of keys) {
    const v = values[key];
    params[key] = (v instanceof Date ? (toApiDate(v) ?? '') : cellText(v)).trim();
  }
  return keys.length > 0 && keys.every((k) => params[k] === '') ? null : params;
}

/** Ô đầu form `key` có phải ô cha của lưới có nguồn `g` không (so không phân biệt hoa thường). */
export function isGridSourceParent(g: SourceGridDef, key: string): boolean {
  const k = key.trim().toUpperCase();
  return isSqlSourceGrid(g) && gridSourceParams(g).some((p) => p.toUpperCase() === k);
}

/**
 * Dòng backend trả về ⇒ dòng của lưới: đủ mọi cột (cột không có trong kết quả để `''` cho người dùng nhập),
 * khoá theo đúng `fieldKey` của cột (backend trả khoá viết HOA), `null` ⇒ `''`.
 */
export function toGridRows(
  cols: SourceGridDef['cols'],
  rows: ReadonlyArray<Record<string, unknown>> | null,
): GridRow[] {
  const colKeys = (cols ?? []).map((c) => c.fieldKey);
  return (rows ?? []).map((src) => {
    const upper = new Map(Object.entries(src ?? {}).map(([k, v]) => [k.toUpperCase(), v]));
    const row: GridRow = {};
    for (const key of colKeys) {
      const v = upper.get(key.toUpperCase());
      row[key] = v ?? '';
    }
    return row;
  });
}

/**
 * Sinh lại dòng khi ô cha đổi mà KHÔNG làm mất phần người dùng đã nhập: dòng mới trùng một dòng cũ ở mọi cột do
 * nguồn điền (`sourceKeys` — vd cùng Ngăn kho) thì giữ nguyên dòng cũ (Khối lượng đã nhập…); dòng không còn trong
 * nguồn (bỏ tick ngăn) thì bỏ. Thứ tự theo kết quả mới.
 */
export function mergeSourceRows(
  oldRows: ReadonlyArray<GridRow>,
  newRows: ReadonlyArray<GridRow>,
  sourceKeys: string[],
): GridRow[] {
  if (sourceKeys.length === 0) {
    return [...newRows];
  }
  const identity = (r: GridRow): string => JSON.stringify(sourceKeys.map((k) => cellText(r[k])));
  const pool = new Map<string, GridRow[]>();
  for (const r of oldRows) {
    const id = identity(r);
    pool.set(id, [...(pool.get(id) ?? []), r]);
  }
  return newRows.map((r) => pool.get(identity(r))?.shift() ?? r);
}

/**
 * Khoá nhận diện dòng khi sinh lại: các cột nguồn có điền (có khoá trong kết quả) TRỪ cột người dùng tự nhập
 * (FREE_ENTRY_WIDGETS) — dòng "A3/1" giữ Khối lượng đã sửa dù nguồn gợi ý số khác.
 */
export function rowIdentityKeys(
  cols: SourceGridDef['cols'],
  rows: ReadonlyArray<Record<string, unknown>> | null,
): string[] {
  const returned = new Set((rows ?? []).flatMap((r) => Object.keys(r ?? {}).map((k) => k.toUpperCase())));
  return (cols ?? [])
    .filter((c) => returned.has(c.fieldKey.toUpperCase()))
    .filter((c) => !FREE_ENTRY_WIDGETS.has((c.widget ?? '').trim().toUpperCase()))
    .map((c) => c.fieldKey);
}
