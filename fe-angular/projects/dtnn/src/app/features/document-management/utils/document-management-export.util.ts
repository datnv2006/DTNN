import { scalarText } from '@utils/scalar-text';

/** Ô CSV: bọc nháy kép khi có dấu phẩy, nháy kép hoặc xuống dòng; nháy kép nhân đôi. */
const csvCell = (value: unknown): string => {
  const text = scalarText(value);
  return /[",\r\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text;
};

/**
 * Dựng nội dung CSV (UTF-8 có BOM để Excel đọc đúng tiếng Việt).
 * Repo chưa có thư viện xuất `.xlsx` nên "Xuất danh sách" của màn văn bản xuất `.csv`.
 */
export const buildCsv = (headers: readonly string[], rows: readonly (readonly unknown[])[]): string =>
  `﻿${[headers, ...rows].map((r) => r.map(csvCell).join(',')).join('\r\n')}`;
