import type { ValidatorFn } from '@angular/forms';

/**
 * Chuỗi toàn dấu cách (tab, xuống dòng…) coi như CHƯA NHẬP.
 *
 * `Validators.required` chỉ bắt chuỗi rỗng nên `"   "` lọt qua, lên backend rồi mới bị báo bằng
 * toast. Trả khóa lỗi `required` để dùng lại `customMessages.required` có sẵn ở template —
 * "Chưa nhập mã điểm kết nối." hiện ngay dưới ô như khi để trống hẳn.
 */
export const notBlank: ValidatorFn = (control) =>
  typeof control.value === 'string' && control.value.trim() === '' ? { required: true } : null;

const utf8 = new TextEncoder();

/**
 * Giới hạn theo BYTE UTF-8, không theo số ký tự.
 *
 * Cột ITG_ENDPOINT khai `VARCHAR2(n)` không kèm CHAR nên Oracle tính theo BYTE (đo trên DB DEV:
 * `CHAR_USED = 'B'`); chữ có dấu tiếng Việt chiếm 2–3 byte, đếm `length` là vẫn vỡ ORA-12899 và
 * toast hiện nguyên câu INSERT. Dùng khóa lỗi chuẩn `maxlength` để `customMessages.maxlength` của
 * `cmmValidation` hiểu.
 */
export const maxBytes =
  (max: number): ValidatorFn =>
  (control) => {
    const value = control.value;
    if (typeof value !== 'string' || value === '') {
      return null;
    }
    const actualLength = utf8.encode(value).length;
    return actualLength > max ? { maxlength: { requiredLength: max, actualLength } } : null;
  };
