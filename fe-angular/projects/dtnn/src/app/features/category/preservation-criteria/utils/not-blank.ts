import type { AbstractControl, ValidationErrors } from '@angular/forms';

/**
 * Bắt buộc có ít nhất một ký tự không phải khoảng trắng — `Validators.required` cho chuỗi "   " đi qua.
 * Trả lỗi `required` (cùng khoá với Validators.required) để dùng chung thông báo "Vui lòng nhập: <tên trường>"
 * (chi_tieu_so_bq.md: Not Null, tính cả chuỗi chỉ có khoảng trắng).
 */
export function notBlank(control: AbstractControl): ValidationErrors | null {
  const value = control.value;
  return typeof value === 'string' && value.trim().length === 0 ? { required: true } : null;
}
