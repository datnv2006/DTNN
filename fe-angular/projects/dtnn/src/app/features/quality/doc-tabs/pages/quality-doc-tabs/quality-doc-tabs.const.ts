import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition, StatusType } from '@cdtnn-core/ui';
import type { DocType, DocTypeField } from '@features/category/doc-type/dto/doc-type.dto';
import { parseFieldKeys } from '@features/document-dynamic/utils/document-field-dependency.util';
import { isPlainNumberText } from '@features/document-dynamic/utils/document-form-layout.util';
import { formatNumber } from '@utils/format-number';
import { scalarText } from '@utils/scalar-text';
import {
  effectiveClickAction,
  hiddenFieldKeys,
  isColumnSortable,
  isNumberColumn,
  visibleListCols,
} from './quality-doc-list-config';

/**
 * `DOC_HEADER.APPROVAL_STATUS` → badge + khóa i18n. Mã theo BE `AppConstants.ApprovalStatus` (inout-service):
 * `DuThao` · `ChoDuyet` · `DaDuyet` · `TuChoi` · `DaHuy` — KHÔNG phải `DU_THAO`… (đo DEV 29/09). Mã lạ hiện nguyên mã.
 */
export const QUALITY_DOC_APPROVAL: Record<string, { status: StatusType; labelKey: string }> = {
  DuThao: { status: 'disabled', labelKey: 'qualityDocTabs.approval.draft' },
  ChoDuyet: { status: 'blue', labelKey: 'qualityDocTabs.approval.pending' },
  DaDuyet: { status: 'active', labelKey: 'qualityDocTabs.approval.approved' },
  TuChoi: { status: 'danger', labelKey: 'qualityDocTabs.approval.rejected' },
  DaHuy: { status: 'danger', labelKey: 'qualityDocTabs.approval.cancelled' },
};

/** Đặc tả QLCL: Sửa/Xóa chỉ với Dự thảo — bản Từ chối cũng KHÔNG sửa được (chỉ Xem văn bản). */
export function isQualityDocEditable(approvalStatus?: string | null): boolean {
  return !approvalStatus || approvalStatus === 'DuThao';
}

export interface QualityDocColumnTemplates {
  docNo: TemplateRef<unknown>;
  date: TemplateRef<unknown>;
  status: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
  /** Ô của cột lấy theo cấu hình `DOC_TYPE_LIST_COL` (giá trị ở DOC_ATTR hoặc cột DOC_HEADER). */
  attr: TemplateRef<unknown>;
}

const statusColumn = (t: QualityDocColumnTemplates, index: number): ColumnDefinition => ({
  header: 'qualityDocTabs.column.approvalStatus',
  field: 'approvalStatus',
  width: '150px',
  tdClassName: 'text-center',
  thClassName: 'text-center',
  customTemplate: t.status,
  index,
});

const actionColumn = (t: QualityDocColumnTemplates, index: number): ColumnDefinition => ({
  header: 'common.action',
  field: '',
  width: '120px',
  isFrozen: true,
  alignFrozen: 'right',
  customTemplate: t.action,
  index,
});

/** Bộ cột mặc định — dùng khi chứng từ chưa cấu hình cột danh sách ở `DOC_TYPE_LIST_COL`. */
const defaultColumns = (t: QualityDocColumnTemplates): ColumnDefinition[][] => [
  [
    { header: 'qualityDocTabs.column.docNo', field: 'docNo', width: '220px', customTemplate: t.docNo, index: 1 },
    { header: 'qualityDocTabs.column.contractNo', field: 'contractNo', width: '180px', index: 2 },
    { header: 'qualityDocTabs.column.abstractText', field: 'abstractText', width: '280px', index: 3 },
    {
      header: 'qualityDocTabs.column.createdAt',
      field: 'createdAt',
      width: '130px',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      customTemplate: t.date,
      index: 4,
    },
    statusColumn(t, 5),
    actionColumn(t, 6),
  ],
];

/**
 * Cột của lưới danh sách QLCL: có cấu hình `DOC_TYPE_LIST_COL` ⇒ dựng theo cấu hình (bỏ dòng STATUS=0, xếp theo
 * SORT_ORDER) rồi thêm Trạng thái + Thao tác; chưa cấu hình ⇒ bộ cột mặc định. Cột trạng thái khai ở cấu hình
 * (APPROVAL_STATUS/EXECUTION_STATUS) bị bỏ vì lưới đã tự vẽ cột Trạng thái. Cùng quy tắc với màn `document-list`.
 */
export const QUALITY_DOC_LIST_COLUMNS = (
  t: QualityDocColumnTemplates,
  docType?: Pick<DocType, 'fields' | 'listCols'> | null,
): ColumnDefinition[][] => {
  const listCols = visibleListCols(docType);
  if (listCols.length === 0) {
    return defaultColumns(t);
  }
  const labelByKey = new Map((docType?.fields ?? []).map((f) => [f.fieldKey, f.label]));
  const hidden = hiddenFieldKeys(listCols);
  const cols: ColumnDefinition[] = listCols.map((c, i) => {
    const isDocNo = c.fieldKey === 'DOC_NO';
    const clickAction = effectiveClickAction(c);
    return {
      header: c.label || labelByKey.get(c.fieldKey) || c.fieldKey,
      // Ô Số biên bản đọc `docNo` của dòng (template docNo), các ô khác tra theo `fieldKey`.
      field: c.fieldKey,
      fieldKey: c.fieldKey,
      ...(c.widthPx ? { width: `${c.widthPx}px` } : {}),
      customTemplate: isDocNo && clickAction === 'DOC_DETAIL' ? t.docNo : t.attr,
      clickAction,
      clickTarget: c.clickTarget ?? null,
      // Cột số: căn phải (đúng md — cột số căn phải, cột chữ căn trái).
      ...(isNumberColumn(docType, c.fieldKey) ? { tdClassName: 'text-right', thClassName: 'text-right' } : {}),
      // IS_SORTABLE: chỉ khoá lưu ở DOC_HEADER mới sắp xếp được (DOC_ATTR không sắp xếp ở DB).
      ...(isColumnSortable(c) ? { isShowSort: true } : {}),
      // IS_DEFAULT = 0: ẩn lúc mở màn, người dùng bật lại bằng nút chọn cột của bảng.
      ...(hidden.has(c.fieldKey) ? { hidden: true } : {}),
      index: i + 1,
    };
  });
  return [[...cols, statusColumn(t, cols.length + 1), actionColumn(t, cols.length + 2)]];
};

/** Cột cấu hình đang dùng — xem `visibleListCols`: bỏ cột tắt và cột trạng thái, xếp theo `sortOrder`. */
export { visibleListCols as activeQualityListCols } from './quality-doc-list-config';

/**
 * Cột của tab theo cấu hình loại chứng từ; `cell` = template ô thường (chữ/nhãn, kèm liên kết nếu cột khai hành động
 * bấm vào). Chưa khai cột ⇒ bộ cột mặc định.
 */
export function qualityDocColumns(
  docType: DocType | null | undefined,
  t: Omit<QualityDocColumnTemplates, 'attr'> & { cell: TemplateRef<unknown> },
): ColumnDefinition[][] {
  return QUALITY_DOC_LIST_COLUMNS({ ...t, attr: t.cell }, docType);
}

// ===== Giá trị ô: tra nhãn cho cột lưu mã/ID =====================================================================

/** Widget mà giá trị lưu là MÃ/ID (vd Điểm kho lưu 9) — danh sách phải tra nhãn để hiện tên thay vì mã. */
const LABELED_WIDGETS = new Set(['SELECT', 'MULTISELECT', 'RADIO', 'LABEL', 'TREESELECT', 'MULTITREESELECT']);

/** Trường đầu form của cột cần tra nhãn (giá trị là mã/ID); `null` = in thẳng giá trị. */
export function labeledListField(docType: DocType | null | undefined, fieldKey: string): DocTypeField | null {
  const field = (docType?.fields ?? []).find((f) => f.fieldKey === fieldKey);
  return field && LABELED_WIDGETS.has((field.widget ?? '').toUpperCase()) ? field : null;
}

const QUALITY_LOCATION_FIELD = 'QUALITY_LOCATION_ID';

/** Giá trị ô cha (DEPENDS_ON) của một dòng — tham số tra nhãn, giống form gửi khi nạp danh sách chọn. */
export function labelParams(
  field: DocTypeField,
  attrs: Record<string, unknown> | null | undefined,
): Record<string, string> {
  const params: Record<string, string> = {};
  for (const key of parseFieldKeys(field.dependsOn)) {
    params[key] = paramText(attrs?.[key]);
    // Biểu mẫu QLCL: Điểm kho/Kho tra tên theo ô cây, nhưng ô cây không được lưu xuống DOC_ATTR. Nguồn SQL đi ngược
    // lên cây kho từ nút đã chọn, nên dùng chính ID của cấp đó vẫn ra đúng tên.
    if (key === QUALITY_LOCATION_FIELD && !params[key]) {
      params[key] = paramText(attrs?.[field.fieldKey]);
    }
  }
  return params;
}

/** Giá trị ô cha → chuỗi tham số; đối tượng (không mong đợi) ghi dạng JSON thay vì "[object Object]". */
function paramText(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  if (typeof value === 'string') {
    return value;
  }
  if (typeof value === 'number' || typeof value === 'boolean' || typeof value === 'bigint') {
    return value.toString();
  }
  return JSON.stringify(value) ?? '';
}

/** Khoá cache bảng nhãn: cùng trường + cùng giá trị ô cha thì dùng chung một lần tra. */
export function labelLookupKey(fieldKey: string, params: Record<string, string>): string {
  return `${fieldKey}|${JSON.stringify(params)}`;
}

/** Giá trị thô của ô: `attrs[FIELD_KEY]`, không có thì thuộc tính camelCase của dòng (DOC_NO → docNo, CREATED_AT …). */
export function rawListValue(row: { attrs?: Record<string, unknown> | null } & object, fieldKey: string): unknown {
  const camel = fieldKey.toLowerCase().replace(/_([a-z])/g, (_, c: string) => c.toUpperCase());
  return row.attrs?.[fieldKey] ?? (row as Record<string, unknown>)[camel];
}

/** Giá trị thô của ô → chuỗi: mảng nối bằng dấu phẩy (như `String(array)` trước đây), kiểu đơn giản giữ nguyên, còn lại rỗng. */
function cellValueText(raw: unknown): string {
  return Array.isArray(raw) ? raw.join(',') : scalarText(raw);
}

/**
 * Chữ hiển thị của ô: trống → "—"; có bảng nhãn thì đổi mã → tên (nhiều mã cách dấu phẩy thì đổi từng mã, mã không có
 * nhãn giữ nguyên); chuỗi ngày ISO → dd/MM/yyyy qua `formatDate`.
 */
export function qualityDocCellText(
  raw: unknown,
  labels: ReadonlyMap<string, string> | null | undefined,
  formatDate: (iso: string) => string,
): string {
  if (raw === null || raw === undefined || raw === '') {
    return '—';
  }
  const text = cellValueText(raw);
  if (labels?.size) {
    const whole = labels.get(text);
    if (whole !== undefined) {
      return whole;
    }
    if (text.includes(',')) {
      return text
        .split(',')
        .map((part) => labels.get(part.trim()) ?? part.trim())
        .join(', ');
    }
  }
  return /^\d{4}-\d{2}-\d{2}/.test(text) ? formatDate(text) || text : text;
}

export interface QualityCellFormat {
  /** Cột số ⇒ `1.234,56`. */
  number?: boolean;
  /** Mã → nhãn (cột lưu mã). */
  labels?: ReadonlyMap<string, string> | null;
}

/** Chữ của ô theo dòng + khoá trường: như `qualityDocCellText`, thêm định dạng số cho cột số chưa có nhãn. */
export function qualityRowCellText(
  row: { attrs?: Record<string, unknown> | null } & object,
  fieldKey: string,
  formatDate: (iso: string) => string,
  format: QualityCellFormat = {},
): string {
  const raw = rawListValue(row, fieldKey);
  if (format.number && !format.labels?.size && raw !== null && raw !== undefined && raw !== '') {
    const text = cellValueText(raw);
    return formatNumber(text) || text;
  }
  if (format.number) {
    // Ô số tự điền nguồn SQL (vd PKTCL Khối lượng khai báo) tra "nhãn" ra chính con số ⇒ vẫn ngăn nghìn
    const text = qualityDocCellText(raw, format.labels, formatDate);
    return isPlainNumberText(text) ? formatNumber(text) || text : text;
  }
  return qualityDocCellText(raw, format.labels, formatDate);
}
