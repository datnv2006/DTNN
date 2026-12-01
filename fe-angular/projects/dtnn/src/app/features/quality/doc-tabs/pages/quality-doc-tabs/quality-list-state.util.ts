import type { QualityFilterDef } from './quality-doc-list-config';
import { betweenControlNames } from './quality-doc-list-config';

/** Chỉ lưu giá trị có nghĩa; Date tự chuyển ISO để URL quay lại/F5 dùng được. */
export function serializeQualityFilters(values: Record<string, unknown>): string | null {
  const entries = Object.entries(values).filter(([, value]) => value !== null && value !== undefined && value !== ''
    && (!Array.isArray(value) || value.length > 0));
  return entries.length ? JSON.stringify(Object.fromEntries(entries)) : null;
}

/** Chỉ nhận control của cấu hình hiện tại, khôi phục đúng kiểu Date cho datepicker. */
export function restoreQualityFilters(raw: string | null, defs: QualityFilterDef[]): Record<string, unknown> {
  const parsed = parseFilterObject(raw);
  if (!parsed) {
    return {};
  }
  const restored: Record<string, unknown> = {};
  for (const def of defs) {
    const names = def.op === 'BETWEEN' ? Object.values(betweenControlNames(def)) : [def.controlName];
    for (const name of names) {
      const value = Object.hasOwn(parsed, name) ? restoreFilterValue(def, parsed[name]) : undefined;
      if (value !== undefined) {
        restored[name] = value;
      }
    }
  }
  return restored;
}

/** JSON hỏng hoặc không phải object thường → `null`. */
function parseFilterObject(raw: string | null): Record<string, unknown> | null {
  if (!raw) {
    return null;
  }
  try {
    const value = JSON.parse(raw);
    return value && typeof value === 'object' && !Array.isArray(value) ? value : null;
  } catch {
    return null;
  }
}

/** Giá trị sai kiểu với control → `undefined` (bỏ qua). */
function restoreFilterValue(def: QualityFilterDef, value: unknown): unknown {
  if (def.kind === 'date') {
    if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}/.test(value)) {
      return undefined;
    }
    const date = new Date(value);
    return Number.isFinite(date.getTime()) ? date : undefined;
  }
  const isScalar = (item: unknown): boolean => typeof item === 'string' || typeof item === 'number';
  return isScalar(value) || (Array.isArray(value) && value.every(isScalar)) ? value : undefined;
}
