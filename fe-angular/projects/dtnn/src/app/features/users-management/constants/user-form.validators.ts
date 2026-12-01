import type { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

const encoder = new TextEncoder();

/**
 * Giới hạn theo BYTE UTF-8, không theo ký tự: cột Oracle `VARCHAR2(n)` của DB đếm byte
 * (AL32UTF8 + NLS_LENGTH_SEMANTICS=BYTE), chữ có dấu như "ễ" chiếm 3 byte.
 * Lỗi trả `{ maxBytes: { max, actual } }`.
 */
export function utf8MaxBytes(max: number): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = typeof control.value === 'string' ? control.value.trim() : '';
    const actual = encoder.encode(value).length;
    return actual > max ? { maxBytes: { max, actual } } : null;
  };
}

/** Bắt buộc có ít nhất một ký tự không phải khoảng trắng (Validators.required cho "   " đi qua). */
export function notBlank(control: AbstractControl): ValidationErrors | null {
  const value = control.value;
  return typeof value === 'string' && value.length > 0 && value.trim().length === 0 ? { required: true } : null;
}
