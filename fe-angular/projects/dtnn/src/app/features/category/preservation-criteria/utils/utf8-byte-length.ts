import type { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** Số byte UTF-8 của chuỗi — đơn vị giới hạn của cột VARCHAR2 (NLS_LENGTH_SEMANTICS = BYTE): chữ có dấu chiếm 2–3 byte. */
export function utf8ByteLength(value: string | null | undefined): number {
  return value ? new TextEncoder().encode(value).length : 0;
}

/**
 * Giá trị không được vượt `max` BYTE (khác `Validators.maxLength` đếm ký tự: chuỗi có dấu ít ký tự vẫn vượt cột DB và
 * BE nổ ORA-12899). Lỗi `maxbytes` mang `requiredLength` / `actualLength` để dựng thông báo.
 */
export function maxUtf8Bytes(max: number): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = typeof control.value === 'string' ? control.value.trim() : '';
    const actualLength = utf8ByteLength(value);
    return actualLength > max ? { maxbytes: { requiredLength: max, actualLength } } : null;
  };
}
