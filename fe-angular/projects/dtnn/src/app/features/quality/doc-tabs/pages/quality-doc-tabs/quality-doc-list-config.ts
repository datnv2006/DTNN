import type { DocType, DocTypeField, DocTypeListCol } from '@features/category/doc-type/dto/doc-type.dto';
import type { DocFieldFilterParam } from '@features/document-dynamic/dto/document-dynamic.dto';
import { isGroupedNumberKey } from '@features/document-dynamic/utils/document-form-layout.util';
import { isStatusListCol } from '@features/document-dynamic/pages/document-list/document-list.const';
import { toApiDate } from '@utils/format-date';
import { scalarText } from '@utils/scalar-text';

/**
 * Cấu hình `DOC_TYPE_LIST_COL` → hành vi của lưới danh sách QLCL: cột ẩn/hiện mặc định, sắp xếp, ô lọc nâng cao,
 * hành động khi bấm vào ô. Hàm thuần (không đụng Angular) để kiểm thử.
 */

type ListConfig = Pick<DocType, 'fields' | 'listCols'> | null | undefined;

/** Cột còn hiệu lực, xếp theo SORT_ORDER; chưa bỏ cột trạng thái (bộ lọc vẫn cần). */
export function activeListCols(docType: ListConfig): DocTypeListCol[] {
  return (docType?.listCols ?? [])
    .filter((c) => c.status !== 0)
    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
}

/** Cột hiện trên lưới: bỏ cột trạng thái (lưới tự vẽ). */
export function visibleListCols(docType: ListConfig): DocTypeListCol[] {
  return activeListCols(docType).filter((c) => !!c.fieldKey && !isStatusListCol(c.fieldKey));
}

/**
 * `IS_DEFAULT = 0` ⇒ ẩn lúc mở màn (người dùng bật lại bằng nút chọn cột). Luôn chừa ít nhất một cột hiện —
 * không thì lưới trắng.
 */
export function hiddenFieldKeys(cols: readonly DocTypeListCol[]): Set<string> {
  const hidden = cols.filter((c) => c.isDefault === 0).map((c) => c.fieldKey);
  return hidden.length >= cols.length ? new Set() : new Set(hidden);
}

// ───────────────────────────── Hiển thị giá trị ô ─────────────────────────────

/** Trường của chứng từ theo khoá (chỉ trường đầu form). */
export function fieldByKey(docType: ListConfig, fieldKey: string): DocTypeField | undefined {
  return (docType?.fields ?? []).find((f) => f.fieldKey === fieldKey);
}

/** Cột số ⇒ căn phải (kể cả cột năm). */
export function isNumberColumn(docType: ListConfig, fieldKey: string): boolean {
  const field = fieldByKey(docType, fieldKey);
  return (
    String(field?.dataType ?? '').toUpperCase() === 'NUMBER' || String(field?.widget ?? '').toUpperCase() === 'NUMBER'
  );
}

/**
 * Cột số được định dạng ngăn nghìn `1.234,56`. Cột NĂM (PLAN_YEAR…) và cột mã/ID là số nhưng không phải đại lượng ⇒ hiện nguyên
 * `2026`, không phải `2.026`; vẫn căn phải theo `isNumberColumn`.
 */
export function isGroupedNumberColumn(docType: ListConfig, fieldKey: string): boolean {
  return isNumberColumn(docType, fieldKey) && isGroupedNumberKey(fieldKey);
}

// ───────────────────────────── Sắp xếp ─────────────────────────────

/**
 * Thuộc tính `DocHeader` (BE) được phép làm khoá sắp xếp. Khoá lưu ở DOC_ATTR không sắp xếp được ở DB nên
 * `IS_SORTABLE` chỉ có hiệu lực với các khoá này.
 */
const SORTABLE_HEADER_PROPS: ReadonlySet<string> = new Set([
  'docNo',
  'approvedDate',
  'planYear',
  'dispatchNo',
  'method',
  'orderNo',
  'contractNo',
  'contractSignDate',
  'startDate',
  'endDate',
  'deadlineDate',
  'abstractText',
  'approvalStatus',
  'inspectionKind',
  'planNo',
  'decisionNo',
  'voucherNo',
  'createdAt',
  'createdBy',
  'updatedAt',
  'updatedBy',
]);

export function toCamelCase(fieldKey: string): string {
  return fieldKey.toLowerCase().replace(/_([a-z])/g, (_, c: string) => c.toUpperCase());
}

/** Tên thuộc tính `DocHeader` để gửi BE sắp xếp; `null` = khoá không sắp xếp được. */
export function sortPropOf(fieldKey: string | null | undefined): string | null {
  if (!fieldKey) {
    return null;
  }
  if (SORTABLE_HEADER_PROPS.has(fieldKey)) {
    return fieldKey;
  }
  const camel = toCamelCase(fieldKey);
  return SORTABLE_HEADER_PROPS.has(camel) ? camel : null;
}

export function isColumnSortable(col: Pick<DocTypeListCol, 'fieldKey' | 'isSortable'>): boolean {
  return col.isSortable === 1 && sortPropOf(col.fieldKey) !== null;
}

// ───────────────────────────── Lọc nâng cao ─────────────────────────────

export type QualityFilterKind = 'text' | 'number' | 'date' | 'select';
export type QualityFilterOp = 'EQ' | 'LIKE' | 'BETWEEN' | 'IN';
export type QualityFilterOptionSource = 'status' | 'ap-domain' | 'remote';

export interface QualityFilterDef {
  fieldKey: string;
  label: string;
  op: QualityFilterOp;
  kind: QualityFilterKind;
  /** Chọn nhiều giá trị (toán tử IN). */
  multiple: boolean;
  /** Nguồn danh sách chọn khi `kind = 'select'`. */
  optionSource: QualityFilterOptionSource | null;
  /** `AP_DOMAIN.TYPE` khi nguồn là `ap-domain`. */
  sourceRef: string | null;
  /** Tên ô trong FormGroup (BETWEEN thêm hậu tố `_from` / `_to`). */
  controlName: string;
}

const SELECT_WIDGETS: ReadonlySet<string> = new Set(['SELECT', 'MULTISELECT', 'RADIO']);

function normalizeOp(op: string | null | undefined): QualityFilterOp | null {
  const upper = String(op ?? '')
    .trim()
    .toUpperCase();
  return upper === 'EQ' || upper === 'LIKE' || upper === 'BETWEEN' || upper === 'IN' ? upper : null;
}

function headerField(docType: ListConfig, fieldKey: string): DocTypeField | undefined {
  return (docType?.fields ?? []).find((f) => f.fieldKey === fieldKey);
}

function kindOf(field: DocTypeField | undefined): QualityFilterKind {
  const widget = String(field?.widget ?? '').toUpperCase();
  const dataType = String(field?.dataType ?? '').toUpperCase();
  if (widget === 'DATE' || widget === 'DATETIME' || dataType === 'DATE' || dataType === 'DATETIME') {
    return 'date';
  }
  if (widget === 'NUMBER' || dataType === 'NUMBER' || dataType === 'INTEGER' || dataType === 'DECIMAL') {
    return 'number';
  }
  return 'text';
}

type DefBase = Pick<QualityFilterDef, 'fieldKey' | 'label' | 'controlName'>;

const selectDef = (
  base: DefBase,
  configured: QualityFilterOp | null,
  optionSource: QualityFilterOptionSource,
  sourceRef: string | null,
): QualityFilterDef => {
  const op = configured === 'IN' ? 'IN' : 'EQ';
  return { ...base, op, kind: 'select', multiple: op === 'IN', optionSource, sourceRef };
};

/** Nguồn danh sách chọn khai riêng ở trường (AP_DOMAIN / SQL / API); `null` = ô nhập tay. */
function fieldOptionSource(
  field: DocTypeField | undefined,
): { source: QualityFilterOptionSource; ref: string | null } | null {
  const sourceKind = String(field?.sourceKind ?? '').toUpperCase();
  const isSelect = SELECT_WIDGETS.has(String(field?.widget ?? '').toUpperCase());
  if (!isSelect) {
    return null;
  }
  if (sourceKind === 'AP_DOMAIN') {
    return { source: 'ap-domain', ref: field?.sourceRef ?? null };
  }
  return sourceKind === 'SQL' || sourceKind === 'API' ? { source: 'remote', ref: null } : null;
}

function filterDefOf(docType: ListConfig, c: DocTypeListCol): QualityFilterDef {
  const field = headerField(docType, c.fieldKey);
  const configured = normalizeOp(c.filterOp);
  const base: DefBase = {
    fieldKey: c.fieldKey,
    label: c.filterLabel || c.label || field?.label || c.fieldKey,
    controlName: `f_${c.fieldKey}`,
  };

  if (c.fieldKey.toUpperCase() === 'APPROVAL_STATUS') {
    return selectDef(base, configured, 'status', null);
  }
  const optionSource = fieldOptionSource(field);
  if (optionSource) {
    return selectDef(base, configured, optionSource.source, optionSource.ref);
  }
  const kind = kindOf(field);
  const op = configured ?? 'EQ';
  return { ...base, op, kind, multiple: false, optionSource: null, sourceRef: null };
}

/**
 * Các ô lọc nâng cao: cột bật `IN_ADV_FILTER`, xếp theo `FILTER_SORT_ORDER` (thiếu thì theo `SORT_ORDER`),
 * nhãn `FILTER_LABEL` → `LABEL` → nhãn trường. Ô dựng theo kiểu của trường, toán tử theo `FILTER_OP`.
 */
export function buildFilterDefs(docType: ListConfig): QualityFilterDef[] {
  return activeListCols(docType)
    .filter((c) => c.inAdvFilter === 1)
    .sort((a, b) => (a.filterSortOrder ?? a.sortOrder ?? 0) - (b.filterSortOrder ?? b.sortOrder ?? 0))
    .map((c) => filterDefOf(docType, c));
}

export type FilterFormValue = Record<string, unknown>;

export function betweenControlNames(def: Pick<QualityFilterDef, 'controlName'>): { from: string; to: string } {
  return { from: `${def.controlName}_from`, to: `${def.controlName}_to` };
}

/** Tên mọi ô cần có trong FormGroup của khối lọc. */
export function filterControlNames(defs: readonly QualityFilterDef[]): string[] {
  return defs.flatMap((d) => {
    if (d.op === 'BETWEEN') {
      const { from, to } = betweenControlNames(d);
      return [from, to];
    }
    return [d.controlName];
  });
}

function textOf(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  if (value instanceof Date) {
    return toApiDate(value) ?? '';
  }
  return (Array.isArray(value) ? value.join(',') : scalarText(value)).trim();
}

function betweenFilter(def: QualityFilterDef, form: FilterFormValue): DocFieldFilterParam | null {
  const names = betweenControlNames(def);
  const from = textOf(form[names.from]);
  const to = textOf(form[names.to]);
  return from || to ? { fieldKey: def.fieldKey, ...(from ? { from } : {}), ...(to ? { to } : {}) } : null;
}

function inFilter(def: QualityFilterDef, form: FilterFormValue): DocFieldFilterParam | null {
  const raw = form[def.controlName];
  const parts: unknown[] = Array.isArray(raw) ? raw : scalarText(raw).split(',');
  const values = parts.map((v) => textOf(v)).filter((v) => v !== '');
  return values.length > 0 ? { fieldKey: def.fieldKey, values } : null;
}

function singleFilter(def: QualityFilterDef, form: FilterFormValue): DocFieldFilterParam | null {
  const value = textOf(form[def.controlName]);
  return value ? { fieldKey: def.fieldKey, value } : null;
}

function filterOf(def: QualityFilterDef, form: FilterFormValue): DocFieldFilterParam | null {
  if (def.op === 'BETWEEN') {
    return betweenFilter(def, form);
  }
  return def.op === 'IN' ? inFilter(def, form) : singleFilter(def, form);
}

/** Giá trị form → danh sách ô lọc gửi BE (`fieldFilters`); ô trống bỏ qua. Toán tử BE tự lấy từ cấu hình. */
export function toFieldFilters(defs: readonly QualityFilterDef[], form: FilterFormValue): DocFieldFilterParam[] {
  return defs.map((def) => filterOf(def, form)).filter((f): f is DocFieldFilterParam => f !== null);
}

// ───────────────────────────── Bấm vào ô ─────────────────────────────

export type QualityCellClick = 'DOC_DETAIL' | 'URL' | 'REF_DOC';

/**
 * Hành động hiệu lực của ô: `CLICK_ACTION` của cột; cột Số biên bản (DOC_NO) để trống ⇒ `DOC_DETAIL` như mặc định
 * của từ điển. Chạy được từ danh sách: `DOC_DETAIL`, `URL`, `REF_DOC` (đích tra qua DOC_CROSS_REF — ô chỉ bấm được
 * khi dòng thật sự có liên kết). PROCESS, CATALOG, TAB, DOWNLOAD hiện chữ thường — không hiện link chết.
 */
export function effectiveClickAction(col: Pick<DocTypeListCol, 'fieldKey' | 'clickAction'>): QualityCellClick | null {
  const configured = String(col.clickAction ?? '')
    .trim()
    .toUpperCase();
  const action = configured || (col.fieldKey === 'DOC_NO' ? 'DOC_DETAIL' : '');
  return action === 'DOC_DETAIL' || action === 'URL' || action === 'REF_DOC' ? action : null;
}

/** Khoá tra đích liên kết của một ô: chứng từ nguồn + vai (`CLICK_TARGET`). */
export function refLinkKey(docHeaderId: number | null | undefined, linkType: string | null | undefined): string {
  return `${docHeaderId ?? ''}|${String(linkType ?? '')
    .trim()
    .toUpperCase()}`;
}

/**
 * Đích của `URL`: thay `{FIELD_KEY}` bằng giá trị của dòng (mã hoá URL). Còn khoá chưa có giá trị, hoặc không phải
 * đường dẫn `http(s)://` / `/…` ⇒ `null` (không bấm được).
 */
export function resolveClickUrl(
  target: string | null | undefined,
  lookup: (fieldKey: string) => string,
): string | null {
  const template = String(target ?? '').trim();
  if (!template) {
    return null;
  }
  let missing = false;
  const url = template.replace(/\{(\w+)\}/g, (_, key: string) => {
    const value = lookup(key);
    if (!value) {
      missing = true;
    }
    return encodeURIComponent(value);
  });
  if (missing || !/^(https?:\/\/|\/(?!\/))/i.test(url)) {
    return null;
  }
  return url;
}
