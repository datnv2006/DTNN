import type { DocType, DocTypeListCol } from '../../../category/doc-type/dto/doc-type.dto';
import type { DocFieldFilterParam } from '../../dto/document-dynamic.dto';

export interface DocumentFilterDefinition {
  fieldKey: string;
  label: string;
  kind: 'text' | 'number' | 'date' | 'range' | 'status' | 'executionStatus' | 'year';
  rangeInputType?: 'date' | 'number' | 'text';
}

export interface DocumentFilterValue {
  value?: string;
  from?: string;
  to?: string;
}

/** Hidden columns may still be search fields; do not discard their metadata. */
export function defaultListColumns(config: DocType | null): DocTypeListCol[] {
  return (config?.listCols ?? [])
    .filter((column) => column.status !== 0 && column.isDefault !== 0)
    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
}

/**
 * Tên các ô mà ô tìm nhanh của loại chứng từ đang mở tìm theo (`DOC_TYPE_LIST_COL.IN_QUICK_SEARCH`, cùng nguồn với BE
 * `DocListSearchResolver`) — dùng làm chữ gợi ý để mỗi thẻ báo đúng nó tìm theo số nào. Tên viết thường chữ đầu cho liền câu,
 * giữ nguyên chữ viết tắt (QĐ, BB).
 */
export function quickSearchFieldNames(config: DocType | null): string[] {
  const fields = new Map((config?.fields ?? []).map((field) => [field.fieldKey, field]));
  const names = (config?.listCols ?? [])
    .filter((column) => column.status !== 0 && column.inQuickSearch === 1)
    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
    .map((column) => (column.label || fields.get(column.fieldKey)?.label || '').trim())
    .filter((name) => name.length > 0)
    .map((name) => (/^\p{Lu}\p{Ll}/u.test(name) ? name.charAt(0).toLowerCase() + name.slice(1) : name));
  return [...new Set(names)];
}

export function documentFilterDefinitions(config: DocType | null): DocumentFilterDefinition[] {
  const fields = new Map((config?.fields ?? []).map((field) => [field.fieldKey, field]));
  return (config?.listCols ?? [])
    .filter((column) => column.status !== 0 && column.inAdvFilter === 1)
    .filter((column) => config?.requireApproval !== 0 || column.fieldKey !== 'APPROVAL_STATUS')
    .sort((a, b) => (a.filterSortOrder ?? a.sortOrder ?? 0) - (b.filterSortOrder ?? b.sortOrder ?? 0))
    .map<DocumentFilterDefinition>((column) => {
      const field = fields.get(column.fieldKey);
      const dataType = field?.dataType?.toUpperCase();
      const isDate = dataType === 'DATE' || dataType === 'DATETIME' || field?.widget === 'DATE' || field?.widget === 'DATETIME';
      const isNumber = dataType === 'NUMBER' || field?.widget === 'NUMBER';
      const isRange = column.filterOp?.toUpperCase() === 'BETWEEN';
      const inputType = filterInputType(isDate, isNumber);
      return {
        fieldKey: column.fieldKey,
        label: column.filterLabel || column.label || field?.label || column.fieldKey,
        ...(isRange ? { rangeInputType: inputType } : {}),
        kind: filterKind(column.fieldKey, isRange, inputType),
      };
    });
}

function filterInputType(isDate: boolean, isNumber: boolean): NonNullable<DocumentFilterDefinition['rangeInputType']> {
  if (isDate) {
    return 'date';
  }
  if (isNumber) {
    return 'number';
  }
  return 'text';
}

function filterKind(
  fieldKey: string,
  isRange: boolean,
  inputType: NonNullable<DocumentFilterDefinition['rangeInputType']>,
): DocumentFilterDefinition['kind'] {
  if (fieldKey === 'APPROVAL_STATUS') {
    return 'status';
  }
  if (fieldKey === 'EXECUTION_STATUS') {
    return 'executionStatus';
  }
  if (isRange) {
    return 'range';
  }
  if (fieldKey === 'PLAN_YEAR') {
    return 'year';
  }
  return inputType;
}

/** Only send configured, non-empty filters; the server owns SQL and operators. */
export function documentFieldFilters(
  definitions: DocumentFilterDefinition[],
  values: Record<string, DocumentFilterValue>,
): DocFieldFilterParam[] {
  return definitions.flatMap((definition) => {
    const input = values[definition.fieldKey];
    if (!input) {
      return [];
    }
    if (definition.kind === 'range') {
      const from = input.from?.trim();
      const to = input.to?.trim();
      return from || to ? [{ fieldKey: definition.fieldKey, ...(from ? { from } : {}), ...(to ? { to } : {}) }] : [];
    }
    const value = input.value?.trim();
    return value ? [{ fieldKey: definition.fieldKey, value }] : [];
  });
}
