import type { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** Khóa lỗi của luật "Số lượng > 0" — khớp `[customMessages]` của ô Số lượng trên bìa sổ. */
export const POSITIVE_QTY_ERROR = 'positive';

/**
 * Số lượng hàng lưu kho trên bìa sổ phải LỚN HƠN 0 (tester 16/10: "bắt buộc là số thực dương > 0"; backend chặn cùng
 * điều kiện). `Validators.min(0)` không đủ vì nó cho phép đúng 0.
 *
 * Ô trống trả `null` — để `Validators.required` báo thiếu, tránh hai lỗi chồng nhau trên cùng một ô.
 */
export const positiveQtyValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const value = control.value;
  if (value === null || value === undefined || value === '') {
    return null;
  }
  const qty = Number(value);
  return Number.isNaN(qty) || qty <= 0 ? { [POSITIVE_QTY_ERROR]: true } : null;
};

/** Phím tạo ra số âm / số mũ trên `input type=number`: "-", "+", "e", "E". */
const NON_POSITIVE_QTY_KEYS = new Set(['-', '+', 'e', 'E']);

/**
 * Chặn ngay khi gõ các phím khiến Số lượng thành âm (tester 21/10: gõ "-13" hoặc bấm mũi tên xuống vẫn ra số âm, chỉ
 * báo lỗi). Mũi tên do `[attr.min]="0"` trên ô chặn; validator vẫn giữ cho trường hợp dán chuỗi âm.
 *
 * @returns `true` khi đã chặn phím.
 */
export function blockNegativeQtyKey(event: KeyboardEvent): boolean {
  if (!NON_POSITIVE_QTY_KEYS.has(event.key)) {
    return false;
  }
  event.preventDefault();
  return true;
}

/**
 * Chữ gõ ở ô lọc "Số lượng" (MỘT ô chữ, khớp chứa — md dòng 22) → chuỗi số backend khớp chứa được: dấu chấm thập phân,
 * không dấu ngăn nghìn, không khoảng trắng.
 *
 * Danh sách hiển thị số theo vi-VN ("50.000", "12,5") nên người dùng hay gõ đúng như đang nhìn: dấu chấm có đúng 3 chữ số
 * theo sau (và lặp lại) coi là ngăn nghìn ("1.500" → "1500"), dấu phẩy là thập phân ("12,5" → "12.5"). Chữ không phải
 * số giữ nguyên để backend không khớp dòng nào — không đoán ý người dùng. Rỗng → rỗng (không lọc).
 */
export function normalizeQtyKeyword(raw?: string | null): string {
  const text = (raw ?? '').replaceAll(/\s+/g, '');
  if (/^\d{1,3}(\.\d{3})+(,\d+)?$/.test(text)) {
    return text.replaceAll('.', '').replace(',', '.');
  }
  if (/^\d*,\d+$/.test(text)) {
    return text.replace(',', '.');
  }
  return text;
}
