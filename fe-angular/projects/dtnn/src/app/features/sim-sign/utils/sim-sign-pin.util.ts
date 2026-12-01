export const PIN_REQUIRED_MESSAGE = 'Vui lòng nhập mã PIN.';
export const PIN_FORMAT_MESSAGE = 'Mã PIN gồm 4–8 chữ số.';
export const PIN_MIN_LENGTH = 4;
export const PIN_MAX_LENGTH = 8;

const PIN_PATTERN = /^\d{4,8}$/; // = PIN_MIN_LENGTH..PIN_MAX_LENGTH

/** Kiểm mã PIN gõ trên web: bắt buộc, chỉ chữ số, 4–8 ký tự (khoảng trắng hai đầu bị bỏ). Trả câu lỗi hoặc `null`. */
export function validatePin(pin: string | null | undefined): string | null {
  const value = (pin ?? '').trim();
  if (!value) {
    return PIN_REQUIRED_MESSAGE;
  }
  return PIN_PATTERN.test(value) ? null : PIN_FORMAT_MESSAGE;
}
