import type { DocFieldRule } from '@features/category/doc-type/dto/doc-type.dto';
import { evaluateApplyWhen, expressionMentions, type FieldValues, parseFieldKeys } from './document-field-dependency.util';

/**
 * Kiểm tra luật `DOC_FIELD_RULE` phía FE — cùng ngữ nghĩa với `DocFieldValidationService` của config-engine-service
 * (REQUIRED · MIN_LEN · MAX_LEN · REGEX · MIN · MAX · COMPARE · UNIQUE trong lưới · EXPR), để người dùng thấy lỗi ngay
 * trên form thay vì đợi BE từ chối lúc lưu. BE vẫn kiểm lại khi lưu và là nơi duy nhất so trùng với chứng từ khác.
 *
 * Dữ liệu vào là chuỗi đúng như gửi BE (`attrs` / `gridAttrs`: ngày `yyyy-MM-dd`, nhiều giá trị nối bằng dấu phẩy).
 */

export type GridRowsByKey = Record<string, Record<string, string>[]>;

export interface RuleViolation {
  /** ERROR = chặn lưu; WARN = chỉ cảnh báo. */
  severity: 'ERROR' | 'WARN';
  fieldKey: string;
  message: string;
}

/**
 * Bước đang kiểm — biến `STEP` riêng của APPLY_WHEN (như BE `DocFieldExpressionEvaluator.STEP`): `SAVE` khi Lưu / Lưu
 * nháp, `SUBMIT` khi "Lưu và gửi duyệt" / "Gửi duyệt". Luật khai `STEP = 'SUBMIT' AND ...` không chặn Lưu nháp.
 */
export const RULE_STEP = { SAVE: 'SAVE', SUBMIT: 'SUBMIT' } as const;
export type RuleStep = (typeof RULE_STEP)[keyof typeof RULE_STEP];
const STEP_KEY = 'STEP';

export interface DocRuleContext {
  /** Giá trị các ô đầu form (đã quy về chuỗi, ô ẩn theo VISIBLE_WHEN là `''`). */
  attrs: Record<string, string>;
  gridAttrs: GridRowsByKey;
  /** Khoá trường đầu form / cột của mọi lưới — phân biệt luật áp cho ô đầu form hay cột lưới. */
  headerKeys: ReadonlySet<string>;
  gridFieldKeys: ReadonlySet<string>;
  /** Ô đầu form đang ẩn theo VISIBLE_WHEN: không kiểm luật (người dùng không thấy, không nhập được). */
  hiddenHeaderKeys?: ReadonlySet<string>;
  dataTypeOf: (fieldKey: string) => string | undefined;
  labelOf: (fieldKey: string) => string;
  gridNameOf: (gridKey: string) => string;
  /** Giá trị dùng xét APPLY_WHEN (giá trị form + ngữ cảnh như DIRECTION). */
  applyWhenValues: FieldValues;
  /** Bước đang kiểm, chỉ dùng cho luật có APPLY_WHEN nhắc `STEP`; thiếu ⇒ `SAVE` (như `validate` bên BE). */
  step?: RuleStep;
  /**
   * Dịch `MSG_KEY` của luật; trả `null` khi khoá không có bản dịch ⇒ dùng câu mặc định theo tên trường. `{0}` = tên trường,
   * `{1}`… = `args` của luật (COMPARE: giá trị ô kiểm, nhãn ô đem so, giá trị ô đem so — giống BE).
   */
  translateMessage?: (msgKey: string, fieldLabel: string, args?: readonly string[]) => string | null;
  /** Mốc "hôm nay" cho MIN/MAX kiểu ngày (`TODAY`); mặc định ngày hiện tại. */
  today?: Date;
}

export const RULE_KIND = {
  REQUIRED: 'REQUIRED',
  MIN: 'MIN',
  MAX: 'MAX',
  MIN_LEN: 'MIN_LEN',
  MAX_LEN: 'MAX_LEN',
  REGEX: 'REGEX',
  COMPARE: 'COMPARE',
  UNIQUE: 'UNIQUE',
  EXPR: 'EXPR',
} as const;

const TODAY = 'TODAY';
const TODAY_OFFSET = /^TODAY\s*(?:([+-])\s*(\d{1,3}))?$/i;
/** Luật cần nhiều hơn giá trị của chính ô (chứng từ khác, cả lưới) — không dùng làm validator từng ô. */
const CROSS_RECORD_KINDS: ReadonlySet<string> = new Set([RULE_KIND.UNIQUE, RULE_KIND.EXPR]);
const AGGREGATE_FUNCTION = /^(ROW_COUNT|SUM|COUNT_DISTINCT)\(([^)]+)\)$/;
/** EXPR so ngưỡng: `<HÀM>(...) <op> <số>`. */
const AGGREGATE_BOUND = /^([A-Z_]+\([^)]+\))\s*(<=|>=|!=|<>|<|>|=)\s*(-?\d+(?:\.\d+)?)$/;
/** `FIELD op HÀM(...)` — toán tử 2 ký tự đứng trước để `>=` không bị tách ở dấu `=` (BE !481 `evalExprRule`). */
const FIELD_BOUND = /^([A-Za-z_]\w*)\s*(<=|>=|!=|<>|<|>|=)\s*(.+)$/;
const ISO_DATE = /^\d{4}-\d{2}-\d{2}/;

const kindOf = (rule: DocFieldRule): string => String(rule.ruleKind ?? '').trim().toUpperCase();
const isBlank = (value: string | null | undefined): boolean => value === null || value === undefined || value.trim() === '';

export const isWarnRule = (rule: DocFieldRule): boolean => String(rule.severity ?? '').trim().toUpperCase() === 'WARN';

/** Luật đang bật — render API đã lọc sẵn và không gửi `status`, nên thiếu `status` coi như đang bật. */
export const isActiveRule = (rule: DocFieldRule): boolean => rule.status === undefined || rule.status === null || rule.status === 1;

// ───────────────────────────── API ─────────────────────────────

/** Kiểm mọi luật (đầu form + lưới), trả danh sách vi phạm theo thứ tự luật. */
export function validateDocRules(rules: readonly DocFieldRule[], ctx: DocRuleContext): RuleViolation[] {
  const violations: RuleViolation[] = [];
  for (const rule of rules) {
    const fieldKey = rule.fieldKey;
    const grid = isGridRule(rule, ctx);
    if (!grid && ctx.hiddenHeaderKeys?.has(fieldKey)) {
      continue;
    }
    if (!appliesNow(rule, grid, ctx)) {
      continue;
    }
    violations.push(...ruleViolations(rule, grid, ctx));
  }
  return violations;
}

/** APPLY_WHEN của luật có nhắc `STEP` (token định danh, không tính chữ trong dấu nháy) — như `mentions` bên BE. */
export const ruleMentionsStep = (rule: DocFieldRule): boolean => expressionMentions(rule.applyWhen, STEP_KEY);

/**
 * Luật có áp dụng lúc này không. Luật nhắc `STEP`: tính APPLY_WHEN trên giá trị ô đầu form + `STEP` (ô form cùng tên
 * không đè được), kể cả luật cột lưới — cùng BE. Luật khác giữ nguyên cách cũ: ô đầu form xét APPLY_WHEN, còn cột lưới
 * luôn áp dụng vì BE chưa hỗ trợ APPLY_WHEN trên cột lưới (FE không chặn nhiều hơn BE).
 */
function appliesNow(rule: DocFieldRule, grid: boolean, ctx: DocRuleContext): boolean {
  if (ruleMentionsStep(rule)) {
    const values = Object.fromEntries(Object.entries(ctx.applyWhenValues).filter(([key]) => key.toUpperCase() !== STEP_KEY));
    return evaluateApplyWhen(rule.applyWhen, { ...values, [STEP_KEY]: ctx.step ?? RULE_STEP.SAVE });
  }
  return grid || evaluateApplyWhen(rule.applyWhen, ctx.applyWhenValues);
}

/**
 * Lỗi đầu tiên (mức ERROR) của các luật áp cho MỘT ô đầu form — dùng làm validator từng ô. Bỏ UNIQUE (cần so với chứng
 * từ khác, chỉ BE làm được) và EXPR (tính trên cả lưới, kiểm lúc lưu).
 */
export function firstHeaderFieldError(
  fieldKey: string,
  rules: readonly DocFieldRule[],
  ctx: DocRuleContext,
): string | null {
  const own = rules.filter((r) => r.fieldKey === fieldKey && !CROSS_RECORD_KINDS.has(kindOf(r)));
  return validateDocRules(own, ctx).find((v) => v.severity === 'ERROR')?.message ?? null;
}

/** Cột của một lưới, đủ để xét luật UNIQUE: khoá, loại ô và ô cha (DEPENDS_ON, cách nhau dấu phẩy). */
export interface GridColumnMeta {
  fieldKey: string;
  widget?: string | null;
  dependsOn?: string | null;
}

/**
 * Các cột ô chọn của lưới `gridKey` mà luật UNIQUE mức ERROR đang bật ⇒ FE ẩn giá trị đã chọn ở dòng khác ngay trong
 * danh sách (thay vì báo trùng sau khi chọn). Luật tổ hợp (vd `MEMBER_NAME,MEMBER_POSITION`) chỉ lọc theo cột của luật
 * khi mọi cột còn lại là ô tự động (LABEL) hoặc phụ thuộc cột đó — khi ấy trùng cột này là trùng cả tổ hợp. Luật ở
 * đầu form, luật mức WARN và luật trên cột không phải ô chọn (vd số hiệu nhập tay) không tính.
 */
export function uniqueSelectColumns(
  rules: readonly DocFieldRule[],
  gridKey: string,
  cols: readonly GridColumnMeta[],
): Set<string> {
  const byKey = new Map(cols.map((c) => [c.fieldKey, c]));
  const out = new Set<string>();
  for (const rule of rules) {
    const col = byKey.get(rule.fieldKey);
    const sameGrid = isBlank(rule.gridKey) || rule.gridKey === gridKey;
    if (kindOf(rule) !== RULE_KIND.UNIQUE || isWarnRule(rule) || !col || !sameGrid) {
      continue;
    }
    if (String(col.widget ?? '').toUpperCase() !== 'SELECT') {
      continue;
    }
    const others = uniqueKeys(rule).filter((k) => k !== rule.fieldKey);
    const derived = others.every((k) => {
      const other = byKey.get(k);
      const dependsOnRule = parseFieldKeys(other?.dependsOn).includes(rule.fieldKey);
      return !!other && (String(other.widget ?? '').toUpperCase() === 'LABEL' || dependsOnRule);
    });
    if (derived) {
      out.add(rule.fieldKey);
    }
  }
  return out;
}

/** Giới hạn ký tự nhập cho ô: MAX_LEN mức ERROR không điều kiện (APPLY_WHEN) — lấy giá trị nhỏ nhất; không có ⇒ `null`. */
export function maxLengthOf(fieldKey: string, rules: readonly DocFieldRule[]): number | null {
  const limits = rules
    .filter((r) => r.fieldKey === fieldKey && kindOf(r) === RULE_KIND.MAX_LEN && !isWarnRule(r) && isBlank(r.applyWhen))
    .map((r) => Number.parseInt(String(r.ruleParam ?? '').trim(), 10))
    .filter((n) => Number.isFinite(n) && n > 0);
  return limits.length > 0 ? Math.min(...limits) : null;
}

/** Các khoá ô mà kết quả luật phụ thuộc (ô so sánh, ô trong APPLY_WHEN) — đổi một trong số đó phải kiểm lại ô của luật. */
export function ruleDependencyKeys(rule: DocFieldRule, headerKeys: ReadonlySet<string>): string[] {
  const keys = new Set<string>();
  if (!isBlank(rule.compareField)) {
    keys.add(String(rule.compareField).trim());
  }
  for (const token of (rule.applyWhen ?? '').match(/[A-Za-z_]\w*/g) ?? []) {
    if (headerKeys.has(token)) {
      keys.add(token);
    }
  }
  return [...keys];
}

// ───────────────────────────── Một luật ─────────────────────────────

function isGridRule(rule: DocFieldRule, ctx: DocRuleContext): boolean {
  return !isBlank(rule.gridKey) || (!ctx.headerKeys.has(rule.fieldKey) && ctx.gridFieldKeys.has(rule.fieldKey));
}

function ruleViolations(rule: DocFieldRule, grid: boolean, ctx: DocRuleContext): RuleViolation[] {
  const kind = kindOf(rule);
  if (kind === RULE_KIND.EXPR) {
    return exprViolations(rule, grid, ctx);
  }
  if (kind === RULE_KIND.UNIQUE) {
    return grid ? gridUniqueViolations(rule, ctx) : []; // UNIQUE đầu form so với chứng từ khác: chỉ BE
  }
  return grid ? gridRuleViolations(rule, ctx) : headerRuleViolations(rule, ctx);
}

function headerRuleViolations(rule: DocFieldRule, ctx: DocRuleContext): RuleViolation[] {
  const fieldKey = rule.fieldKey;
  const cellOf = (key: string) => ctx.attrs[key];
  const reason = ruleReason(rule, ctx.attrs[fieldKey], ctx.dataTypeOf(fieldKey), cellOf, ctx);
  return reason === null
    ? []
    : [violation(rule, ctx.labelOf(fieldKey), reason, ctx, messageArgs(rule, ctx.attrs[fieldKey], cellOf, ctx))];
}

/**
 * Tham số câu báo lỗi (MSG_KEY) của luật COMPARE: `{1}` giá trị ô kiểm, `{2}` nhãn ô đem so, `{3}` giá trị ô đem so — vd
 * "nêu cả hai số" (PNK 12b ≤ 12a) chỉ cần cấu hình câu. Luật khác không có tham số.
 */
function messageArgs(
  rule: DocFieldRule,
  value: string | undefined,
  otherValueOf: (fieldKey: string) => string | undefined,
  ctx: DocRuleContext,
): string[] {
  if (kindOf(rule) !== RULE_KIND.COMPARE || isBlank(rule.compareField)) {
    return [];
  }
  const other = String(rule.compareField).trim();
  return [displayValue(value), ctx.labelOf(other), displayValue(otherValueOf(other))];
}

/** Số bỏ số 0 thừa sau dấu thập phân (80.00 ⇒ 80) như BE; giá trị khác giữ nguyên. */
function displayValue(value: string | undefined): string {
  const text = (value ?? '').trim();
  return isNumeric(text) ? String(Number(text)) : text;
}

/** Luật trên cột lưới áp cho TỪNG dòng của lưới chứa cột đó. */
function gridRuleViolations(rule: DocFieldRule, ctx: DocRuleContext): RuleViolation[] {
  const fieldKey = rule.fieldKey;
  const out: RuleViolation[] = [];
  for (const [gridKey, rows] of Object.entries(ctx.gridAttrs)) {
    if (!rows || (!isBlank(rule.gridKey) && String(rule.gridKey).toLowerCase() !== gridKey.toLowerCase())) {
      continue;
    }
    rows.forEach((row, index) => {
      if (isBlank(rule.gridKey) && !(fieldKey in row)) {
        return; // dòng không có cột này thuộc lưới khác
      }
      const label = cellLabel(ctx, ctx.labelOf(fieldKey), gridKey, index + 1);
      const cellOf = (key: string) => row[key];
      const reason = ruleReason(rule, row[fieldKey], ctx.dataTypeOf(fieldKey), cellOf, ctx);
      if (reason !== null) {
        out.push(violation(rule, label, reason, ctx, messageArgs(rule, row[fieldKey], cellOf, ctx)));
      }
    });
  }
  return out;
}

function gridUniqueViolations(rule: DocFieldRule, ctx: DocRuleContext): RuleViolation[] {
  const fieldKey = rule.fieldKey;
  const keys = uniqueKeys(rule);
  const columnLabel = keys.map((k) => ctx.labelOf(k)).join(' + ');
  const out: RuleViolation[] = [];
  for (const [gridKey, rows] of Object.entries(ctx.gridAttrs)) {
    if (!rows?.some((row) => fieldKey in row)) {
      continue;
    }
    const firstRowByTuple = new Map<string, number>();
    rows.forEach((row, index) => {
      const tuple = keys.map((k) => (row[k] ?? '').trim());
      if (tuple.every((v) => v === '')) {
        return;
      }
      const id = JSON.stringify(tuple);
      const first = firstRowByTuple.get(id);
      if (first === undefined) {
        firstRowByTuple.set(id, index + 1);
      } else {
        out.push(violation(rule, cellLabel(ctx, columnLabel, gridKey, index + 1), `trùng với dòng ${first}`, ctx));
      }
    });
  }
  return out;
}

/** `RULE_PARAM` rỗng = chính ô; ngược lại là danh sách FIELD_KEY ngăn cách bằng dấu phẩy. */
function uniqueKeys(rule: DocFieldRule): string[] {
  if (isBlank(rule.ruleParam)) {
    return [rule.fieldKey];
  }
  return String(rule.ruleParam)
    .split(',')
    .map((k) => k.trim())
    .filter((k) => k.length > 0);
}

function cellLabel(ctx: DocRuleContext, columnLabel: string, gridKey: string, rowNo: number): string {
  return `${columnLabel} (bảng ${ctx.gridNameOf(gridKey)}, dòng ${rowNo})`;
}

function violation(
  rule: DocFieldRule,
  fieldLabel: string,
  defaultReason: string,
  ctx: DocRuleContext,
  args: readonly string[] = [],
): RuleViolation {
  const custom = isBlank(rule.msgKey)
    ? null
    : (ctx.translateMessage?.(String(rule.msgKey).trim(), fieldLabel, args) ?? null);
  return {
    severity: isWarnRule(rule) ? 'WARN' : 'ERROR',
    fieldKey: rule.fieldKey,
    message: custom?.trim() ? custom : `${fieldLabel} ${defaultReason}`,
  };
}

// ───────────────────────────── REQUIRED / MIN_LEN / MAX_LEN / REGEX / MIN / MAX / COMPARE ─────────────────────────────

/** Lý do vi phạm của một giá trị, `null` = đạt. */
function ruleReason(
  rule: DocFieldRule,
  value: string | undefined,
  dataType: string | undefined,
  otherValueOf: (fieldKey: string) => string | undefined,
  ctx: DocRuleContext,
): string | null {
  const param = rule.ruleParam ?? null;
  const text = value ?? '';
  const blank = isBlank(value);
  switch (kindOf(rule)) {
    case RULE_KIND.REQUIRED:
      return blank ? 'không được để trống' : null;
    case RULE_KIND.MIN_LEN:
      return blank || param === null || text.length >= parseIntSafe(param) ? null : `phải có ít nhất ${param} ký tự`;
    case RULE_KIND.MAX_LEN:
      return blank || param === null || text.length <= parseIntSafe(param) ? null : `không được dài quá ${param} ký tự`;
    case RULE_KIND.REGEX:
      return blank || param === null || matchesRegex(param, text) ? null : 'không đúng định dạng, vui lòng kiểm tra lại';
    case RULE_KIND.MIN:
      return boundViolation(rule, value, dataType, ctx, 'min');
    case RULE_KIND.MAX:
      return boundViolation(rule, value, dataType, ctx, 'max');
    case RULE_KIND.COMPARE:
      return compareViolation(rule, value, dataType, otherValueOf, ctx);
    default:
      return null; // loại luật lạ: bỏ qua như BE
  }
}

function parseIntSafe(text: string): number {
  const n = Number.parseInt(text.trim(), 10);
  return Number.isNaN(n) ? Number.MAX_SAFE_INTEGER : n;
}

/** Khớp TOÀN BỘ chuỗi như `Pattern.matches` của Java; mẫu không hợp lệ ⇒ coi là đạt (BE mới là nơi báo lỗi cấu hình). */
function matchesRegex(pattern: string, value: string): boolean {
  try {
    return new RegExp(`^(?:${pattern})$`).test(value);
  } catch {
    return true;
  }
}

const isDateType = (dataType: string | undefined): boolean => String(dataType ?? '').toUpperCase() === 'DATE';
const isNumberType = (dataType: string | undefined): boolean => String(dataType ?? '').toUpperCase() === 'NUMBER';

function isNumeric(text: string): boolean {
  return text.trim() !== '' && Number.isFinite(Number(text));
}

/** So sánh 2 giá trị theo kiểu dữ liệu; `null` = không so được (sai định dạng) ⇒ không báo lỗi. */
function compareValues(a: string, b: string, dataType: string | undefined): number | null {
  if (isDateType(dataType)) {
    if (!ISO_DATE.test(a) || !ISO_DATE.test(b)) {
      return null;
    }
    return a.slice(0, 10).localeCompare(b.slice(0, 10));
  }
  if (isNumberType(dataType) || isNumeric(a)) {
    if (!isNumeric(a) || !isNumeric(b)) {
      return null;
    }
    return Math.sign(Number(a) - Number(b));
  }
  if (a < b) {
    return -1;
  }
  return a > b ? 1 : 0;
}

function isoOf(d: Date): string {
  const pad = (n: number): string => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

/**
 * RULE_PARAM ngày tương đối `TODAY` / `TODAY-2` / `TODAY+1` → ngày (0 giờ) tương ứng; không phải dạng này ⇒ null.
 * Cùng luật BE `DocFieldValidationService.todayRelative` (vd Ngày nhập kho PNK lùi tối đa 2 ngày).
 */
export function todayRelativeDate(param: unknown, today: Date = new Date()): Date | null {
  const match = typeof param === 'string' ? TODAY_OFFSET.exec(param.trim()) : null;
  if (!match) {
    return null;
  }
  const d = new Date(today.getFullYear(), today.getMonth(), today.getDate());
  if (match[1]) {
    d.setDate(d.getDate() + (match[1] === '-' ? -1 : 1) * Number(match[2]));
  }
  return d;
}

function boundOf(param: string | null | undefined, date: boolean, ctx: DocRuleContext): string | null {
  if (isBlank(param)) {
    return null;
  }
  const text = String(param).trim();
  const relative = date ? todayRelativeDate(text, ctx.today) : null;
  return relative ? isoOf(relative) : text;
}

function boundText(param: string, bound: string, date: boolean): string {
  if (!date) {
    return bound;
  }
  const [y, m, d] = bound.slice(0, 10).split('-');
  const shown = `${d}/${m}/${y}`;
  return param.trim().toUpperCase() === TODAY ? `ngày hiện tại (${shown})` : `ngày ${shown}`;
}

function boundViolation(
  rule: DocFieldRule,
  value: string | undefined,
  dataType: string | undefined,
  ctx: DocRuleContext,
  side: 'min' | 'max',
): string | null {
  const date = isDateType(dataType);
  const bound = boundOf(rule.ruleParam, date, ctx);
  if (value === undefined || isBlank(value) || bound === null) {
    return null;
  }
  const cmp = compareValues(value, bound, dataType);
  if (cmp === null || (side === 'min' ? cmp >= 0 : cmp <= 0)) {
    return null;
  }
  const text = boundText(String(rule.ruleParam), bound, date);
  if (side === 'min') {
    return date ? `không được trước ${text}` : `không được nhỏ hơn ${text}`;
  }
  return date ? `không được sau ${text}` : `không được lớn hơn ${text}`;
}

function compareViolation(
  rule: DocFieldRule,
  value: string | undefined,
  dataType: string | undefined,
  otherValueOf: (fieldKey: string) => string | undefined,
  ctx: DocRuleContext,
): string | null {
  if (value === undefined || isBlank(value) || isBlank(rule.compareField) || isBlank(rule.compareOp)) {
    return null;
  }
  const other = otherValueOf(String(rule.compareField).trim());
  if (other === undefined || isBlank(other)) {
    return null;
  }
  const cmp = compareValues(value, other, dataType);
  if (cmp === null || compareOk(cmp, String(rule.compareOp))) {
    return null;
  }
  return `phải ${compareOpText(String(rule.compareOp), isDateType(dataType))} ${ctx.labelOf(String(rule.compareField).trim())}`;
}

/** `COMPARE_OP` đúng DDL là GT|GTE|LT|LTE|EQ|NE; nhận thêm ký hiệu toán học cho khoan dung (giống BE). */
function compareOk(cmp: number, op: string): boolean {
  switch (op.trim().toUpperCase()) {
    case 'GT':
    case '>':
      return cmp > 0;
    case 'GTE':
    case '>=':
      return cmp >= 0;
    case 'LT':
    case '<':
      return cmp < 0;
    case 'LTE':
    case '<=':
      return cmp <= 0;
    case 'EQ':
    case '==':
    case '=':
      return cmp === 0;
    case 'NE':
    case '!=':
    case '<>':
      return cmp !== 0;
    default:
      return true;
  }
}

function compareOpText(op: string, date: boolean): string {
  switch (op.trim().toUpperCase()) {
    case 'GT':
    case '>':
      return date ? 'sau' : 'lớn hơn';
    case 'GTE':
    case '>=':
      return date ? 'bằng hoặc sau' : 'lớn hơn hoặc bằng';
    case 'LT':
    case '<':
      return date ? 'trước' : 'nhỏ hơn';
    case 'LTE':
    case '<=':
      return date ? 'bằng hoặc trước' : 'nhỏ hơn hoặc bằng';
    case 'EQ':
    case '==':
    case '=':
      return 'bằng';
    case 'NE':
    case '!=':
    case '<>':
      return 'khác';
    default:
      return 'phù hợp với';
  }
}

// ───────────────────────────── EXPR ─────────────────────────────

function exprViolations(rule: DocFieldRule, grid: boolean, ctx: DocRuleContext): RuleViolation[] {
  const expr = String(rule.ruleParam ?? '').trim();
  if (expr === '') {
    return [];
  }
  const bound = AGGREGATE_BOUND.exec(expr);
  if (bound) {
    return aggregateBoundViolation(rule, bound[1].trim(), bound[2], Number(bound[3]), ctx);
  }
  if (grid) {
    return []; // dạng `FIELD = HÀM(...)` chỉ áp cho ô đầu form; BE cũng bỏ qua
  }
  const parts = FIELD_BOUND.exec(expr);
  if (!parts) {
    return [];
  }
  const op = parts[2];
  const rightExpr = parts[3].trim();
  const computed = evalAggregate(rightExpr, ctx.gridAttrs);
  if (computed === null) {
    return [];
  }
  const leftText = ctx.attrs[rule.fieldKey];
  const actual = isNumeric(leftText ?? '') ? Number(leftText) : null;
  if (op === '=' || op === '==') {
    if (actual !== null && Math.abs(actual - computed) < 1e-9) {
      return [];
    }
    return [violation(rule, ctx.labelOf(rule.fieldKey), `phải bằng ${computed} (${describeAggregate(rightExpr, ctx)})`, ctx)];
  }
  // Ô trống: không so (luật REQUIRED lo); sai số làm tròn coi như bằng
  if (actual === null) {
    return [];
  }
  const diff = Math.abs(actual - computed) < 1e-9 ? 0 : actual - computed;
  if (satisfiesBound(op, diff)) {
    return [];
  }
  const text = `phải ${compareOpText(op, false)} ${computed} (${describeAggregate(rightExpr, ctx)})`;
  return [violation(rule, ctx.labelOf(rule.fieldKey), text, ctx)];
}

function aggregateBoundViolation(
  rule: DocFieldRule,
  aggregate: string,
  op: string,
  limit: number,
  ctx: DocRuleContext,
): RuleViolation[] {
  const computed = evalAggregate(aggregate, ctx.gridAttrs);
  if (computed === null) {
    return [];
  }
  if (satisfiesBound(op, computed - limit)) {
    return [];
  }
  const what = describeAggregate(aggregate, ctx);
  const label = what.charAt(0).toUpperCase() + what.slice(1);
  return [violation(rule, label, `phải ${compareOpText(op, false)} ${limit} (hiện là ${computed})`, ctx)];
}

/** `diff` (= giá trị tính được − giới hạn) có thoả toán tử so sánh `op` không; toán tử lạ coi như `=`. */
function satisfiesBound(op: string, diff: number): boolean {
  switch (op) {
    case '<=':
      return diff <= 0;
    case '>=':
      return diff >= 0;
    case '<':
      return diff < 0;
    case '>':
      return diff > 0;
    case '!=':
    case '<>':
      return diff !== 0;
    default:
      return diff === 0;
  }
}

/** `ROW_COUNT(<LƯỚI>)` · `SUM(<LƯỚI>.<CỘT>)` · `COUNT_DISTINCT(<LƯỚI>.<CỘT>)`; `null` khi biểu thức không đúng dạng. */
export function evalAggregate(expr: string, gridAttrs: GridRowsByKey): number | null {
  const match = AGGREGATE_FUNCTION.exec(expr.trim());
  if (!match) {
    return null;
  }
  const func = match[1];
  const arg = match[2].trim();
  if (func === 'ROW_COUNT') {
    return (gridAttrs[arg] ?? []).length;
  }
  const dot = arg.indexOf('.');
  if (dot < 0) {
    return null;
  }
  const rows = gridAttrs[arg.slice(0, dot).trim()] ?? [];
  const column = arg.slice(dot + 1).trim();
  if (func === 'SUM') {
    return rows.reduce((sum, row) => (isNumeric(row[column] ?? '') ? sum + Number(row[column]) : sum), 0);
  }
  // COUNT_DISTINCT: ô trống không tính là một giá trị
  return new Set(rows.map((row) => (row[column] ?? '').trim()).filter((v) => v !== '')).size;
}

/** Diễn đạt vế HÀM thành lời để người dùng biết con số tính từ đâu, vd `SUM(GOODS.QTY)` → "tổng Số lượng trong bảng …". */
function describeAggregate(expr: string, ctx: DocRuleContext): string {
  const match = AGGREGATE_FUNCTION.exec(expr.trim());
  if (!match) {
    return expr;
  }
  const func = match[1];
  const arg = match[2].trim();
  if (func === 'ROW_COUNT') {
    return `số dòng của bảng ${ctx.gridNameOf(arg)}`;
  }
  const dot = arg.indexOf('.');
  const gridName = ctx.gridNameOf(arg.slice(0, dot).trim());
  const column = ctx.labelOf(arg.slice(dot + 1).trim());
  return func === 'SUM' ? `tổng ${column} trong bảng ${gridName}` : `số ${column} khác nhau trong bảng ${gridName}`;
}
