import { TranslateService } from '@ngx-translate/core';
import { paramValueText } from './param-value-text';

/**
 * Dựng phần "kỳ" trong câu xác nhận của luồng Lập báo cáo / duyệt (prototype `cl-bao-cao-common.js`):
 * `Năm 2026 từ ngày 01/01/2026 đến ngày 31/12/2026`.
 *
 * Tham số là ĐỘNG theo từng báo cáo nên dò theo hậu tố tên (bỏ ký tự lạ, không phân biệt hoa thường):
 * kỳ `…CHUKYBC` / `…PERIOD_TYPE`, thời gian `…TIME`, khoảng ngày `…TuNgay` / `…DenNgay`.
 * Không tìm thấy phần nào thì bỏ phần đó — câu vẫn đọc được.
 */
export function buildPeriodText(
  translate: TranslateService,
  params: Record<string, unknown> | null | undefined,
  periodType?: string | null,
  time?: string | null,
): string {
  const values = params ?? {};
  const type = paramValueText(periodType || findBySuffix(values, ['chukybc', 'periodtype']) || '').toUpperCase();
  const date = parseDate(time || findBySuffix(values, ['time']));
  const parts: string[] = [];

  if (date) {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    if (type === 'T') {
      parts.push(translate.instant('reportViewer.period.month', { month, year }));
    } else if (type === 'Q') {
      parts.push(translate.instant('reportViewer.period.quarter', { quarter: Math.floor(date.getMonth() / 3) + 1, year }));
    } else {
      parts.push(translate.instant('reportViewer.period.year', { year }));
    }
  }

  const from = formatDate(parseDate(findBySuffix(values, ['tungay', 'fromdate'])));
  const to = formatDate(parseDate(findBySuffix(values, ['denngay', 'todate'])));
  if (from && to) {
    parts.push(translate.instant('reportViewer.period.range', { from, to }));
  }
  return parts.join(' ');
}

/**
 * Cột Thời gian của Danh sách báo cáo đã lập theo kỳ (prototype `gao-xuat-kho/script.js` `formatThoiGian`, MD chung 3.2):
 * Tháng `mm/yyyy` · Quý `I/yyyy` (số La Mã) · Năm `yyyy` · kỳ khác (Ngày/Tuần) `dd/mm/yyyy`. Không đọc được ngày ⇒ '-'.
 */
export function formatPeriodTime(periodType: string | null | undefined, time: string | null | undefined): string {
  const date = parseDate(time);
  if (!date) {
    return '-';
  }
  const year = date.getFullYear();
  switch (String(periodType || '').toUpperCase()) {
    case 'N':
      return String(year);
    case 'T':
      return `${String(date.getMonth() + 1).padStart(2, '0')}/${year}`;
    case 'Q':
      return `${['I', 'II', 'III', 'IV'][Math.floor(date.getMonth() / 3)]}/${year}`;
    default:
      return formatDate(date);
  }
}

/** "Báo cáo chất lượng gạo xuất kho" → "báo cáo chất lượng gạo xuất kho" (đặt giữa câu). */
export function lowerFirst(text: string | null | undefined): string {
  const value = (text ?? '').trim();
  return value ? value.charAt(0).toLocaleLowerCase('vi') + value.slice(1) : '';
}

/** Gộp khoảng trắng thừa khi một phần của câu bị trống. */
export function tidySentence(text: string): string {
  // Sau bước đầu mọi khoảng trắng đã là MỘT dấu cách ⇒ bước sau so đúng 1 dấu cách (không `\s+` — tránh backtracking).
  return text.replace(/\s+/g, ' ').replace(/ ([?.,])/g, '$1').trim();
}

function findBySuffix(values: Record<string, unknown>, suffixes: string[]): unknown {
  for (const [key, value] of Object.entries(values)) {
    const normalized = key.replace(/[^a-zA-Z0-9]/g, '').toLowerCase();
    if (value !== null && value !== undefined && value !== '' && suffixes.some((s) => normalized.endsWith(s))) {
      return value;
    }
  }
  return null;
}

/** Nhận `Date`, `dd/MM/yyyy` (biên ra API của FE) hoặc `yyyy-MM-dd` (LocalDate backend trả về). */
function parseDate(value: unknown): Date | null {
  if (value instanceof Date) {
    return Number.isNaN(value.getTime()) ? null : value;
  }
  if (typeof value !== 'string') {
    return null;
  }
  const vn = /^(\d{1,2})\/(\d{1,2})\/(\d{4})/.exec(value);
  if (vn) {
    return new Date(Number(vn[3]), Number(vn[2]) - 1, Number(vn[1]));
  }
  const iso = /^(\d{4})-(\d{2})-(\d{2})/.exec(value);
  return iso ? new Date(Number(iso[1]), Number(iso[2]) - 1, Number(iso[3])) : null;
}

function formatDate(date: Date | null): string {
  if (!date) {
    return '';
  }
  const day = String(date.getDate()).padStart(2, '0');
  const month = String(date.getMonth() + 1).padStart(2, '0');
  return `${day}/${month}/${date.getFullYear()}`;
}
