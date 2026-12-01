import { AbstractControl, ValidationErrors } from '@angular/forms';

/**
 * Quy định chung #32 — trường bắt buộc không nhận chuỗi chỉ toàn dấu cách.
 *
 * `Validators.required` của Angular chỉ coi `null` / `''` là rỗng nên `"   "` lọt qua; service cắt
 * khoảng trắng rồi gửi `''` lên, backend chặn và báo bằng toast — lỗi không hiện tại trường và con
 * trỏ không về được ô lỗi (#22, #34). Trả `{ required: true }` để `cmmValidation` hiện đúng câu
 * "bắt buộc" như ô để trống.
 */
export function requiredNoWhitespace(control: AbstractControl): ValidationErrors | null {
  return String(control.value ?? '').trim().length === 0 ? { required: true } : null;
}
