/**
 * Đếm dòng gộp nhiều lưới cho DEFAULT_EXPR — để thanh tổng hợp kiểu "Tổng số chỉ tiêu: n · Đạt: n · Không đạt: n" khai được bằng
 * cấu hình thay vì viết riêng cho từng chứng từ:
 * - `COUNT_IF(G1|G2.FIELD, v1[, v2…])` — số dòng có FIELD bằng một trong các giá trị (chữ trần `0`, `DAT` hoặc chuỗi `'Đạt'`).
 * - `COUNT_FILLED(G1|G2.F1|F2…)` — số dòng có ít nhất một cột trong danh sách đã nhập (dòng để trống không tính).
 *
 * Chỉ đếm lưới đang hiện (VISIBLE_WHEN của khối lưới): lưới ẩn vẫn có thể giữ dòng (vd lưới nguồn SQL tự nạp theo ô cha) nhưng
 * không thuộc form người dùng đang thấy. Backend tính y hệt ở `DocGridCountExpr`.
 */

type GridRows = Record<string, Record<string, unknown>[]>;

/** Lưới có đang hiện hay không; không truyền thì coi mọi lưới đều hiện. */
export type GridVisible = (gridKey: string) => boolean;

const NAME = String.raw`[A-Z_]\w*`;
const NAMES = String.raw`${NAME}(?:\s*\|\s*${NAME})*`;
const VALUE = String.raw`'(?:[^']|'')*'|[\w.-]+`;
const COUNT_IF_RE = new RegExp(String.raw`^COUNT_IF\s*\(\s*(${NAMES})\s*\.\s*(${NAME})\s*((?:,\s*(?:${VALUE})\s*)+)\)$`, 'i');
const COUNT_FILLED_RE = new RegExp(String.raw`^COUNT_FILLED\s*\(\s*(${NAMES})\s*\.\s*(${NAMES})\s*\)$`, 'i');
const VALUE_TOKEN_RE = /'((?:[^']|'')*)'|([\w.-]+)/g;

export function isGridCountExpr(expr: string | null | undefined): boolean {
  const normalized = (expr ?? '').trim();
  return COUNT_IF_RE.test(normalized) || COUNT_FILLED_RE.test(normalized);
}

/** Số dòng đếm được; `undefined` khi không phải COUNT_IF / COUNT_FILLED. */
export function evaluateGridCount(
  expr: string | null | undefined,
  grids: GridRows,
  visible?: GridVisible,
): number | undefined {
  const normalized = (expr ?? '').trim();
  const countIf = COUNT_IF_RE.exec(normalized);
  if (countIf) {
    const values = new Set([...countIf[3].matchAll(VALUE_TOKEN_RE)].map((m) => m[1]?.replaceAll("''", "'") ?? m[2]));
    return rowsOf(grids, countIf[1], visible).filter((row) => values.has(cellText(row, countIf[2]))).length;
  }
  const filled = COUNT_FILLED_RE.exec(normalized);
  if (filled) {
    const cols = splitNames(filled[2]);
    return rowsOf(grids, filled[1], visible).filter((row) => cols.some((col) => cellText(row, col) !== '')).length;
  }
  return undefined;
}

function splitNames(names: string): string[] {
  return names.split('|').map((name) => name.trim());
}

function rowsOf(grids: GridRows, gridKeys: string, visible?: GridVisible): Record<string, unknown>[] {
  return splitNames(gridKeys).flatMap((wanted) => {
    const entry = Object.entries(grids).find(([key]) => key.toUpperCase() === wanted.toUpperCase());
    return entry && (!visible || visible(entry[0])) ? entry[1] ?? [] : [];
  });
}

function cellText(row: Record<string, unknown>, fieldKey: string): string {
  const entry = Object.entries(row ?? {}).find(([key]) => key.toUpperCase() === fieldKey.toUpperCase());
  const value = entry?.[1];
  return value === null || value === undefined ? '' : String(value).trim();
}
