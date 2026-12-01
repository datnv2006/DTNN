/**
 * Phụ thuộc giữa các trường của form chứng từ động (DOC_TYPE_FIELD):
 * - `DEPENDS_ON`: danh sách FIELD_KEY cha, phân cách phẩy. Giá trị các ô cha được gửi kèm khi xin danh sách
 *   chọn (`p.<FIELD_KEY>`) — backend gán vào `:<FIELD_KEY>` của câu SQL nguồn. Hậu tố `?` đánh dấu cha tuỳ chọn.
 * - `VISIBLE_WHEN`: biểu thức điều kiện hiện, vd `GOODS_CLASS = 'VT' AND METHOD = 'XUAT_XBAN'`.
 */

import { toApiDate } from '@utils/format-date';
import { amountInWords } from './number-words.util';
import { evaluateGridCount, isGridCountExpr, type GridVisible } from './grid-count-expr.util';

/** Khoá ẩn mang lượt chạy quy trình: cả chuỗi QĐ → Lệnh → Phiếu → Biên bản cùng một giá trị. */
export const PROCESS_INSTANCE_FIELD_KEY = 'PROCESS_INSTANCE_ID';

export type FieldValues = Record<string, unknown>;

/** Dữ liệu các lưới theo GRID_KEY, dùng khi tính DEFAULT_EXPR. */
export type GridValues = Record<string, Record<string, unknown>[]>;

/** `'A, B?'` → `['A', 'B']`; dùng khoá thật để đọc giá trị và cập nhật các ô con. */
export function parseFieldKeys(dependsOn?: string | null): string[] {
  return (dependsOn ?? '')
    .split(',')
    .map((k) => k.trim().replace(/\?$/, '').trim())
    .filter((k) => k.length > 0);
}

/** Cha có hậu tố `?`: chưa có giá trị vẫn gọi nguồn, backend bind NULL. */
export function optionalFieldKeys(dependsOn?: string | null): ReadonlySet<string> {
  return new Set(parseFieldKeys((dependsOn ?? '').split(',').filter((k) => k.trim().endsWith('?')).join(',')));
}

export function isEmptyValue(v: unknown): boolean {
  return v === null || v === undefined || (typeof v === 'string' && v.trim() === '') || (Array.isArray(v) && v.length === 0);
}

/**
 * Tham số gửi kèm khi xin danh sách chọn: trả `null` khi thiếu cha bắt buộc;
 * bỏ tham số của cha tuỳ chọn đang trống, giữ giá trị của các cha đã điền.
 */
export function buildDependencyParams(
  keys: string[], values: FieldValues, optional: ReadonlySet<string> = new Set(),
): Record<string, string> | null {
  const params: Record<string, string> = {};
  for (const key of keys) {
    const v = values[key];
    if (isEmptyValue(v)) {
      if (optional.has(key)) {
        continue;
      }
      return null;
    }
    params[key] = toParamValue(v);
  }
  return params;
}

function toParamValue(v: unknown): string {
  // Ô ngày giữ `Date`: String(Date) ra "Wed Oct 14 2026 …" nên nguồn SQL không đọc được `:DOC_DATE` → gửi `yyyy-MM-dd`
  if (v instanceof Date) {
    return toApiDate(v) ?? '';
  }
  if (Array.isArray(v)) {
    return v.join(',');
  }
  return String(v);
}

/** Khoá ô mang nhóm hàng của phiếu (mã nhóm đang chọn hoặc `?goodsGroup=`), dùng trong VISIBLE_WHEN / APPLY_WHEN (vd Muối không có Loại kiểm tra). */
export const GOODS_GROUP_FIELD_KEY = 'GOODS_GROUP';

// ===== VISIBLE_WHEN =====================================================================================
// Ngữ pháp: expr := term (OR term)* · term := factor (AND factor)* · factor := NOT factor | (expr) | cmp | TRUE | FALSE
// cmp := KEY (= | != | <>) literal | KEY [NOT] IN (literal, ...). literal: 'chuỗi' hoặc số. So sánh theo chuỗi.

// Ghép từ các nhóm bắt đánh số 1..7 (xem `toToken`): chuỗi · số · toán tử · ( · ) · , · định danh.
const TOKEN_RE: RegExp = new RegExp(
  String.raw`\s*(?:` +
    [
      "'((?:[^']|'')*)'",
      String.raw`(-?\d+(?:\.\d+)?)`,
      '(!=|<>|=)',
      String.raw`(\()`,
      String.raw`(\))`,
      '(,)',
      String.raw`([A-Za-z_][\w.]*)`,
    ].join('|') +
    ')',
  'y',
);

type Token = { t: 'id' | 'str' | 'op' | 'lp' | 'rp' | 'comma'; v: string };

function tokenize(expr: string): Token[] {
  const re = TOKEN_RE;
  const out: Token[] = [];
  let pos = 0;
  while (pos < expr.length) {
    re.lastIndex = pos;
    const m = re.exec(expr);
    if (!m) {
      if (expr.slice(pos).trim() === '') {
        break;
      }
      throw new Error(`Không đọc được VISIBLE_WHEN tại "${expr.slice(pos)}"`);
    }
    pos = re.lastIndex;
    out.push(toToken(m));
  }
  return out;
}

/** Nhóm bắt của `tokenize` → token: 1 chuỗi · 2 số · 3 toán tử · 4 ( · 5 ) · 6 , · 7 định danh. */
function toToken(m: RegExpExecArray): Token {
  if (m[1] !== undefined) {
    return { t: 'str', v: m[1].replaceAll("''", "'") };
  }
  if (m[2] !== undefined) {
    return { t: 'str', v: m[2] };
  }
  if (m[3] !== undefined) {
    return { t: 'op', v: m[3] === '<>' ? '!=' : m[3] };
  }
  if (m[4] !== undefined) {
    return { t: 'lp', v: '(' };
  }
  if (m[5] !== undefined) {
    return { t: 'rp', v: ')' };
  }
  if (m[6] !== undefined) {
    return { t: 'comma', v: ',' };
  }
  return { t: 'id', v: m[7] };
}

class VisibleWhenParser {
  private i = 0;
  constructor(
    private readonly tokens: Token[],
    private readonly ctx: FieldValues,
  ) {}

  parse(): boolean {
    const v = this.expr();
    if (this.i < this.tokens.length) {
      throw new Error('Thừa ký hiệu cuối biểu thức VISIBLE_WHEN');
    }
    return v;
  }

  private peekWord(word: string): boolean {
    const tk = this.tokens[this.i];
    return tk?.t === 'id' && tk.v.toUpperCase() === word;
  }

  private expect(t: Token['t']): Token {
    const tk = this.tokens[this.i++];
    if (tk?.t !== t) {
      throw new Error(`VISIBLE_WHEN thiếu "${t}"`);
    }
    return tk;
  }

  private expr(): boolean {
    let v = this.term();
    while (this.peekWord('OR')) {
      this.i++;
      v = this.term() || v;
    }
    return v;
  }

  private term(): boolean {
    let v = this.factor();
    while (this.peekWord('AND')) {
      this.i++;
      v = this.factor() && v;
    }
    return v;
  }

  private factor(): boolean {
    if (this.peekWord('NOT')) {
      this.i++;
      return !this.factor();
    }
    if (this.peekWord('TRUE') || this.peekWord('FALSE')) {
      return this.tokens[this.i++].v.toUpperCase() === 'TRUE';
    }
    if (this.tokens[this.i]?.t === 'lp') {
      this.i++;
      const v = this.expr();
      this.expect('rp');
      return v;
    }
    const key = this.expect('id').v;
    const actual = this.ctx[key] ?? this.ctx[key.toUpperCase()];
    const actualStr = isEmptyValue(actual) ? '' : String(actual);
    const negate = this.peekWord('NOT');
    if (negate) {
      this.i++;
    }
    if (this.peekWord('IN')) {
      this.i++;
      this.expect('lp');
      const list: string[] = [this.expect('str').v];
      while (this.tokens[this.i]?.t === 'comma') {
        this.i++;
        list.push(this.expect('str').v);
      }
      this.expect('rp');
      return list.includes(actualStr) !== negate;
    }
    const op = this.expect('op').v;
    const expected = this.expect('str').v;
    return op === '=' ? actualStr === expected : actualStr !== expected;
  }
}

/**
 * Tính VISIBLE_WHEN trên `ctx` (giá trị mọi ô của form + ngữ cảnh menu). Rỗng ⇒ hiện.
 * Biểu thức hỏng ⇒ HIỆN và cảnh báo: ẩn nhầm một ô bắt buộc là người dùng không lưu được mà không biết vì sao.
 */
export function evaluateVisibleWhen(expr: string | null | undefined, ctx: FieldValues): boolean {
  if (!expr || expr.trim() === '') {
    return true;
  }
  try {
    return new VisibleWhenParser(tokenize(expr), ctx).parse();
  } catch (e) {
    console.warn('[VISIBLE_WHEN] bỏ qua biểu thức không hợp lệ:', expr, e);
    return true;
  }
}

/**
 * Kiểm tra cú pháp biểu thức điều kiện mà không áp chính sách fallback của từng nơi sử dụng.
 * Trả `null` khi hợp lệ, ngược lại trả mô tả lỗi để màn cấu hình chặn lưu.
 */
export function validateConditionExpression(
  expr: string | null | undefined,
  allowAlways = false,
): string | null {
  const normalized = (expr ?? '').trim();
  if (!normalized || (allowAlways && normalized.toUpperCase() === 'ALWAYS')) {
    return null;
  }
  try {
    new VisibleWhenParser(tokenize(normalized), {}).parse();
    return null;
  } catch (error) {
    return error instanceof Error ? error.message : 'Biểu thức điều kiện không hợp lệ';
  }
}

/**
 * READONLY_WHEN dùng cùng ngữ pháp với VISIBLE_WHEN; `ALWAYS` là bí danh tương thích dữ liệu cũ.
 * Biểu thức lỗi ⇒ không khoá để tránh biến form thành chỉ đọc ngoài ý muốn.
 */
export function evaluateReadonlyWhen(expr: string | null | undefined, ctx: FieldValues): boolean {
  const normalized = (expr ?? '').trim();
  if (!normalized) {
    return false;
  }
  if (normalized.toUpperCase() === 'ALWAYS') {
    return true;
  }
  try {
    return new VisibleWhenParser(tokenize(normalized), ctx).parse();
  } catch (error) {
    console.warn('[READONLY_WHEN] bỏ qua biểu thức không hợp lệ:', expr, error);
    return false;
  }
}

/**
 * READONLY_WHEN của CỘT LƯỚI: cùng ngữ pháp với ô đầu form, nhưng ngữ cảnh = giá trị đầu form GỘP giá trị của chính dòng
 * (khoá cột của dòng ghi đè), để viết được cả `STATUS != 'DRAFT'` lẫn điều kiện theo cột cùng dòng.
 * `header` là hàm để chỉ dựng ngữ cảnh khi biểu thức thật sự cần đánh giá (ô lưới được gọi mỗi lượt change detection):
 * cột không khai READONLY_WHEN (đa số) trả `false` ngay, `ALWAYS` trả `true` không cần ngữ cảnh.
 */
export function evaluateGridCellReadonly(
  expr: string | null | undefined,
  header: () => FieldValues,
  row: Record<string, unknown> | null | undefined,
): boolean {
  const normalized = (expr ?? '').trim();
  if (!normalized) {
    return false;
  }
  if (normalized.toUpperCase() === 'ALWAYS') {
    return true;
  }
  return evaluateReadonlyWhen(normalized, { ...header(), ...row } as FieldValues);
}

/**
 * Lưới bị KHÓA TOÀN BỘ theo điều kiện (vd BBNTBQ Giai đoạn Tổng hợp, BB_NTBQ.md "Khóa form": "ẩn nút xóa/thêm dòng ở các
 * bảng"): mọi cột đang hiện đều chỉ đọc theo đầu form VÀ có ít nhất 1 cột khóa theo điều kiện (không phải `ALWAYS`). Lưới chỉ
 * toàn cột `ALWAYS` / cột không khai READONLY_WHEN giữ nguyên hành vi cũ (không ẩn nút) — tránh đổi màn đang chạy.
 */
export function isGridLockedByCondition(
  cols: readonly { visibleWhen?: string | null; readonlyWhen?: string | null }[] | null | undefined,
  header: () => FieldValues,
): boolean {
  const shown = (cols ?? []).filter((c) => !isAlwaysHidden(c.visibleWhen));
  const conditional = shown.some((c) => {
    const expr = (c.readonlyWhen ?? '').trim();
    return !!expr && expr.toUpperCase() !== 'ALWAYS';
  });
  return conditional && shown.every((c) => evaluateGridCellReadonly(c.readonlyWhen, header, null));
}

/**
 * APPLY_WHEN của DOC_FIELD_RULE (cùng ngữ pháp VISIBLE_WHEN): luật chỉ áp khi biểu thức đúng. Trống hoặc lỗi cú pháp ⇒
 * luôn áp — khớp BE (DocFieldValidationService.applyWhenMatches).
 */
export function evaluateApplyWhen(expr: string | null | undefined, ctx: FieldValues): boolean {
  const normalized = (expr ?? '').trim();
  if (!normalized) {
    return true;
  }
  try {
    return new VisibleWhenParser(tokenize(normalized), ctx).parse();
  } catch (error) {
    console.warn('[APPLY_WHEN] biểu thức không hợp lệ, luôn áp luật:', expr, error);
    return true;
  }
}

/**
 * `expr` có nhắc tên khoá `key` không (định danh, không phân biệt hoa thường; chữ trong dấu nháy không tính). Không đọc
 * được biểu thức ⇒ `false`. Đối xứng `DocFieldExpressionEvaluator.mentions` bên BE.
 */
export function expressionMentions(expr: string | null | undefined, key: string): boolean {
  const normalized = (expr ?? '').trim();
  if (!normalized) {
    return false;
  }
  try {
    const wanted = key.toUpperCase();
    return tokenize(normalized).some((token) => token.t === 'id' && token.v.toUpperCase() === wanted);
  } catch {
    return false;
  }
}

/** `FIRST_ROW(GRID.FIELD)` hoặc `FIRST_ROW(GRID.FIELD, GRID.FIELD)` — họ tên người đầu tiên của lưới (BBBGM), do backend tính. */
const FIRST_ROW_RE = /^FIRST_ROW\s*\(\s*[A-Z_]\w*\.[A-Z_]\w*\s*(?:,\s*[A-Z_]\w*\.[A-Z_]\w*\s*)?\)$/i;
/**
 * `WORDS(FIELD_KEY)` hoặc `WORDS(FIELD_KEY, 'đơn vị')` — đọc giá trị số của ô thành chữ tiếng Việt, kèm đơn vị tính
 * (ô "Bằng chữ" của Bảng kê cân hàng, bang-ke-can-hang.md:218). Tính lại mỗi khi lưới đổi như biểu thức tổng hợp.
 */
const WORDS_RE = /^WORDS\s*\(\s*([A-Z_]\w*)\s*(?:,\s*'((?:[^']|'')*)'\s*)?\)$/i;/** `JOIN_DISTINCT(GRID.FIELD)` — các giá trị khác nhau của cột lưới nối "; " (cột Tên hàng của md 08), do backend tính khi lưu. */
const JOIN_DISTINCT_RE = /^JOIN_DISTINCT\s*\(\s*[A-Z_]\w*\.[A-Z_]\w*\s*\)$/i;
/**
 * `TEXT('Tổng số chỉ tiêu: {COUNT_FILLED(…)} · Đạt: {COUNT_IF(…, 0)}')` — ghép chuỗi hiển thị; mỗi `{…}` là một DEFAULT_EXPR
 * (FIELD_KEY, ROW_COUNT/SUM…, COUNT_IF/COUNT_FILLED). Dấu nháy trong chuỗi viết đôi `''`. Tính lại mỗi khi form/lưới đổi.
 */
const TEXT_RE = /^TEXT\s*\(\s*'((?:[^']|'')*)'\s*\)$/i;
const TEXT_PLACEHOLDER_RE = /\{([^{}]+)\}/g;
const DEFAULT_AGGREGATE_RE = /^(ROW_COUNT|SUM|COUNT_DISTINCT)\s*\(\s*([A-Z_]\w*)(?:\.([A-Z_]\w*))?\s*\)$/i;
const DEFAULT_NUMBER_RE = /^-?\d+(?:\.\d+)?$/;
const DEFAULT_FIELD_RE = /^[A-Za-z_]\w*$/;
const DEFAULT_STRING_RE = /^'(?:[^']|'')*'$/;

/** Mặc định từ nguồn dữ liệu của trường, chỉ nạp giá trị khi thêm mới. */
export function isSourceDefaultExpr(expr: string | null | undefined): boolean {
  return /^SOURCE_VALUE\s*\(\s*\)$/i.test((expr ?? '').trim());
}

/**
 * Lựa chọn DUY NHẤT của nguồn (để tự điền), `null` khi không đúng 1. Ô cây khai `SOURCE_VALUE()` không tính nút nhóm
 * (SELECTABLE = 0, vd Điểm kho) — nguồn cây luôn trả cả nút cha nên "chỉ 1 lựa chọn" nghĩa là chỉ 1 nút chọn được.
 * Ô khác (kể cả ô cây khoá không khai SOURCE_VALUE()) giữ cách đếm cũ: đúng 1 dòng.
 */
export function soleChoice<T extends { selectable?: boolean | null }>(
  field: { widget?: string | null; defaultExpr?: string | null },
  opts: readonly T[],
): T | null {
  const tree = (field.widget ?? '').toUpperCase().endsWith('TREESELECT') && isSourceDefaultExpr(field.defaultExpr);
  const choices = tree ? opts.filter((o) => o.selectable !== false) : opts;
  return choices.length === 1 ? choices[0] : null;
}

/** DEFAULT_EXPR có phải biểu thức tổng hợp cần tính lại khi lưới đổi hay không. */
export function isAggregateDefaultExpr(expr: string | null | undefined): boolean {
  const normalized = (expr ?? '').trim();
  return DEFAULT_AGGREGATE_RE.test(normalized) || WORDS_RE.test(normalized) || TEXT_RE.test(normalized) || isGridCountExpr(normalized);
}

/**
 * Tính DEFAULT_EXPR theo từ vựng cấu hình chứng từ:
 * - `ROW_COUNT(GRID)`
 * - `SUM(GRID.FIELD)`
 * - `COUNT_DISTINCT(GRID.FIELD)`
 * - `COUNT_IF(G1|G2.FIELD, v1[, v2])`, `COUNT_FILLED(G1|G2.F1|F2)` — chỉ đếm lưới `visible` (xem grid-count-expr.util)
 * - `TEXT('… {BIỂU THỨC} …')` — ghép chuỗi hiển thị
 * - `TODAY` — ngày hiện tại cho ô ngày (vd Ngày lập mặc định hôm nay)
 * - `CURRENT_YEAR` — năm hiện tại (vd Năm kế hoạch mặc định năm nay)
 * - hằng chuỗi/số/boolean/null hoặc tên FIELD_KEY để sao chép giá trị trường khác.
 *
 * `undefined` nghĩa là biểu thức không hợp lệ, caller không được ghi đè giá trị hiện có.
 */
export function evaluateDefaultExpr(
  expr: string | null | undefined,
  ctx: FieldValues,
  grids: GridValues,
  visible?: GridVisible,
): unknown {
  const normalized = (expr ?? '').trim();
  if (!normalized) {
    return undefined;
  }
  if (isSourceDefaultExpr(normalized)) {
    return undefined; // Giá trị được nạp bất đồng bộ từ nguồn SQL/API của trường.
  }
  if (FIRST_ROW_RE.test(normalized) || JOIN_DISTINCT_RE.test(normalized)) {
    return undefined; // FIRST_ROW / JOIN_DISTINCT: backend tính khi lưu (FIRST_ROW cần tra tên người dùng), giao diện không đoán
  }

  const aggregate = DEFAULT_AGGREGATE_RE.exec(normalized);
  if (aggregate) {
    return evaluateAggregateDefault(aggregate, grids);
  }
  if (isGridCountExpr(normalized)) {
    return evaluateGridCount(normalized, grids, visible);
  }
  const text = TEXT_RE.exec(normalized);
  if (text) {
    return text[1]
      .replaceAll("''", "'")
      .replace(TEXT_PLACEHOLDER_RE, (_, inner: string) => textPart(evaluateDefaultExpr(inner, ctx, grids, visible)));
  }
  const words = WORDS_RE.exec(normalized);
  if (words) {
    const raw = ctx[words[1]] ?? ctx[words[1].toUpperCase()];
    return amountInWords(typeof raw === 'number' || typeof raw === 'string' ? raw : null, words[2]?.replaceAll("''", "'"));
  }

  if (normalized.toUpperCase() === 'TODAY') {
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    return today;
  }
  if (normalized.toUpperCase() === 'NOW') {
    // Ô ngày giờ: thời điểm hiện tại, bỏ giây (lưu ISO yyyy-MM-ddTHH:mm)
    const now = new Date();
    now.setSeconds(0, 0);
    return now;
  }
  if (normalized.toUpperCase() === 'CURRENT_YEAR') {
    return new Date().getFullYear();
  }
  if (DEFAULT_STRING_RE.test(normalized)) {
    return normalized.slice(1, -1).replaceAll("''", "'");
  }
  if (DEFAULT_NUMBER_RE.test(normalized)) {
    return Number(normalized);
  }
  if (normalized.toUpperCase() === 'TRUE' || normalized.toUpperCase() === 'FALSE') {
    return normalized.toUpperCase() === 'TRUE';
  }
  if (normalized.toUpperCase() === 'NULL') {
    return null;
  }
  if (DEFAULT_FIELD_RE.test(normalized)) {
    return ctx[normalized] ?? ctx[normalized.toUpperCase()];
  }
  console.warn('[DEFAULT_EXPR] bỏ qua biểu thức không hợp lệ:', expr);
  return undefined;
}

/** Kiểm tra DEFAULT_EXPR cho màn cấu hình. */
export function validateDefaultExpression(expr: string | null | undefined): string | null {
  const normalized = (expr ?? '').trim();
  if (!normalized) {
    return null;
  }
  const aggregate = DEFAULT_AGGREGATE_RE.exec(normalized);
  if (aggregate) {
    const fn = aggregate[1].toUpperCase();
    const hasField = !!aggregate[3];
    if (fn === 'ROW_COUNT' ? hasField : !hasField) {
      return fn === 'ROW_COUNT'
        ? 'ROW_COUNT chỉ nhận GRID_KEY'
        : `${fn} cần dạng GRID_KEY.FIELD_KEY`;
    }
    return null;
  }
  const text = TEXT_RE.exec(normalized);
  if (text) {
    return textPlaceholderError(text[1].replaceAll("''", "'"));
  }
  if (
    isSourceDefaultExpr(normalized) ||
    DEFAULT_STRING_RE.test(normalized) ||
    DEFAULT_NUMBER_RE.test(normalized) ||
    ['TRUE', 'FALSE', 'NULL'].includes(normalized.toUpperCase()) ||
    DEFAULT_FIELD_RE.test(normalized) ||
    isRowFormulaExpr(normalized) ||
    FIRST_ROW_RE.test(normalized) ||
    WORDS_RE.test(normalized) ||
    JOIN_DISTINCT_RE.test(normalized) ||
    isGridCountExpr(normalized)
  ) {
    return null;
  }
  return "Chỉ hỗ trợ hằng số, TODAY, CURRENT_YEAR, FIELD_KEY, SOURCE_VALUE(), ROW_COUNT(GRID), SUM(GRID.FIELD), COUNT_DISTINCT(GRID.FIELD), COUNT_IF(G1|G2.FIELD, giá trị), COUNT_FILLED(G1|G2.F1|F2), TEXT('… {biểu thức} …'), FIRST_ROW(GRID.FIELD[, GRID.FIELD]), JOIN_DISTINCT(GRID.FIELD), WORDS(FIELD_KEY[, đơn vị]), công thức cột lưới (vd COST_QTY * COST_PRICE)";
}

/** Giá trị một `{…}` của TEXT thành chữ: rỗng khi chưa có giá trị. */
function textPart(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  return value instanceof Date ? toApiDate(value) ?? '' : String(value);
}

/**
 * Lỗi đầu tiên trong các `{…}` của TEXT. Không nhận biểu thức backend/nguồn mới tính được (SOURCE_VALUE, FIRST_ROW, JOIN_DISTINCT)
 * hay TEXT lồng nhau — giao diện không tính được thì chuỗi hiện sai.
 */
function textPlaceholderError(template: string): string | null {
  const parts = [...template.matchAll(TEXT_PLACEHOLDER_RE)].map((m) => m[1].trim());
  if (!parts.length) {
    return "TEXT cần ít nhất một {biểu thức}, vd TEXT('Tổng: {ROW_COUNT(GRID)}')";
  }
  for (const part of parts) {
    if (isSourceDefaultExpr(part) || FIRST_ROW_RE.test(part) || JOIN_DISTINCT_RE.test(part) || TEXT_RE.test(part)) {
      return `TEXT không nhận {${part}}`;
    }
    const error = validateDefaultExpression(part);
    if (error) {
      return `{${part}}: ${error}`;
    }
  }
  return null;
}

const ROW_FORMULA_TOKEN_RE = /\s*(?:(\d+(?:\.\d+)?)|([A-Za-z_]\w*)|([-+*/()]))/y;

function tokenizeRowFormula(src: string): string[] | null {
  if (!src.trim()) {
    return null;
  }
  const out: string[] = [];
  ROW_FORMULA_TOKEN_RE.lastIndex = 0;
  while (ROW_FORMULA_TOKEN_RE.lastIndex < src.length) {
    const start = ROW_FORMULA_TOKEN_RE.lastIndex;
    const m = ROW_FORMULA_TOKEN_RE.exec(src);
    if (!m) {
      return src.slice(start).trim() ? null : out;
    }
    out.push(m[1] ?? m[2] ?? m[3]);
  }
  return out;
}

// Phép tính của công thức theo dòng: một vế null (chia cho 0 ở đâu đó) thì kết quả null
const addOrNull = (a: number | null, b: number | null): number | null => (a === null || b === null ? null : a + b);
const subtractOrNull = (a: number | null, b: number | null): number | null => (a === null || b === null ? null : a - b);
const multiplyOrNull = (a: number | null, b: number | null): number | null => (a === null || b === null ? null : a * b);
const divideOrNull = (a: number | null, b: number | null): number | null => {
  if (a === null || b === null || b === 0) {
    return null;
  }
  return a / b;
};

/** `null` = chia cho 0; ném lỗi = công thức hỏng. */
function parseRowFormula(tokens: string[], row: Record<string, unknown>): { value: number | null; fields: number; anyValue: boolean } {
  let i = 0;
  let fields = 0;
  let anyValue = false;
  const peek = (t: string) => tokens[i] === t;
  const fieldValue = (key: string): number => {
    const hit = Object.keys(row).find((k) => k.toUpperCase() === key.toUpperCase());
    const raw = hit === undefined ? undefined : row[hit];
    if (isEmptyValue(raw)) {
      return 0;
    }
    const n = Number(String(raw).trim().replaceAll(',', ''));
    if (!Number.isFinite(n)) {
      return 0;
    }
    anyValue = true;
    return n;
  };
  const factor = (): number | null => {
    if (i >= tokens.length) {
      throw new Error('thiếu toán hạng');
    }
    const t = tokens[i++];
    if (t === '-') {
      const v = factor();
      return v === null ? null : -v;
    }
    if (t === '(') {
      const v = expr();
      if (!peek(')')) {
        throw new Error('thiếu ngoặc đóng');
      }
      i++;
      return v;
    }
    if (/^\d/.test(t)) {
      return Number(t);
    }
    if (/^[A-Za-z_]/.test(t)) {
      fields++;
      return fieldValue(t);
    }
    throw new Error(`ký hiệu lạ ${t}`);
  };
  const term = (): number | null => {
    let v = factor();
    while (peek('*') || peek('/')) {
      const times = tokens[i++] === '*';
      const rhs = factor();
      v = times ? multiplyOrNull(v, rhs) : divideOrNull(v, rhs);
    }
    return v;
  };
  const expr = (): number | null => {
    let v = term();
    while (peek('+') || peek('-')) {
      const plus = tokens[i++] === '+';
      const rhs = term();
      v = plus ? addOrNull(v, rhs) : subtractOrNull(v, rhs);
    }
    return v;
  };
  const value = expr();
  if (i < tokens.length) {
    throw new Error('thừa ký hiệu cuối công thức');
  }
  return { value, fields, anyValue };
}

/** DEFAULT_EXPR của cột lưới là công thức số học trên các cột cùng dòng, vd Thành tiền = `COST_QTY * COST_PRICE`. */
export function isRowFormulaExpr(expr: string | null | undefined): boolean {
  const tokens = tokenizeRowFormula(expr ?? '');
  if (!tokens?.some((t) => t.length === 1 && '+-*/'.includes(t))) {
    return false;
  }
  try {
    parseRowFormula(tokens, {});
    return true;
  } catch {
    return false;
  }
}

/**
 * Kết quả công thức theo dòng — đối xứng `DocRowFormula` bên BE (BE tính lại khi lưu). Ô tham gia trống coi là 0,
 * nhưng mọi ô tham gia đều trống ⇒ `undefined` (dòng chưa nhập gì); chia cho 0 / công thức hỏng ⇒ `undefined`.
 */
export function evaluateRowFormula(expr: string | null | undefined, row: Record<string, unknown>): number | undefined {
  const tokens = tokenizeRowFormula(expr ?? '');
  if (!tokens?.length) {
    return undefined;
  }
  try {
    const { value, fields, anyValue } = parseRowFormula(tokens, row ?? {});
    if (value === null || (fields > 0 && !anyValue)) {
      return undefined;
    }
    // Tránh đuôi số lẻ của dấu phẩy động (0.1 * 3 = 0.30000000000000004)
    return Math.round(value * 1e6) / 1e6;
  } catch {
    return undefined;
  }
}

const SINGLE_CHECK_RULE_RE = /^SUM\s*\(\s*([a-z_]\w*)\s*\.\s*([a-z_]\w*)\s*\)\s*(?:<=\s*1|<\s*2|=\s*1)$/i;

/** Luật EXPR `SUM(GRID.FIELD) <= 1` trên cột tick ⇒ cả lưới chỉ một dòng được tick (vd 1 người ký mỗi bảng). */
export function isSingleCheckRuleFor(
  ruleParam: string | null | undefined,
  gridKey: string,
  fieldKey: string,
): boolean {
  const match = SINGLE_CHECK_RULE_RE.exec((ruleParam ?? '').trim());
  return !!match
    && match[1].toUpperCase() === gridKey.toUpperCase()
    && match[2].toUpperCase() === fieldKey.toUpperCase();
}

/** Cột lưới được khai tổng bởi một DEFAULT_EXPR dạng SUM(GRID.FIELD). */
export function isSumDefaultExprFor(
  expr: string | null | undefined,
  gridKey: string,
  fieldKey: string,
): boolean {
  const match = DEFAULT_AGGREGATE_RE.exec((expr ?? '').trim());
  return !!match && match[1].toUpperCase() === 'SUM'
    && match[2].toUpperCase() === gridKey.toUpperCase()
    && (match[3] ?? '').toUpperCase() === fieldKey.toUpperCase();
}

function evaluateAggregateDefault(match: RegExpExecArray, grids: GridValues): unknown {
  const fn = match[1].toUpperCase();
  const fieldKey = match[3];
  const rows = gridRowsOf(grids, match[2]);
  if (fn === 'ROW_COUNT') {
    return fieldKey ? undefined : rows.length;
  }
  if (!fieldKey) {
    return undefined;
  }
  if (fn === 'COUNT_DISTINCT') {
    return new Set(
      rows
        .map((row) => fieldValueOf(row, fieldKey))
        .filter((value) => !isEmptyValue(value))
        .map(String),
    ).size;
  }
  return rows.reduce((total, row) => {
    const value = fieldValueOf(row, fieldKey);
    const normalized = typeof value === 'string' ? value.replaceAll(',', '') : '';
    const number = typeof value === 'number' ? value : Number(normalized);
    return Number.isFinite(number) ? total + number : total;
  }, 0);
}

function gridRowsOf(grids: GridValues, gridKey: string): Record<string, unknown>[] {
  const entry = Object.entries(grids).find(([key]) => key.toUpperCase() === gridKey.toUpperCase());
  return entry?.[1] ?? [];
}

function fieldValueOf(row: Record<string, unknown>, fieldKey: string): unknown {
  const entry = Object.entries(row).find(([key]) => key.toUpperCase() === fieldKey.toUpperCase());
  return entry?.[1];
}

/** `VISIBLE_WHEN = 'FALSE'` — trường luôn ẩn (khoá kỹ thuật như PROCESS_INSTANCE_ID), vẫn giữ giá trị trong form. */
export function isAlwaysHidden(expr?: string | null): boolean {
  return (expr ?? '').trim().toUpperCase() === 'FALSE';
}
