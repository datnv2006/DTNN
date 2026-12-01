/**
 * Khoá Idempotency mới cho MỖI lần người dùng bấm ký (ĐT §6.3): UUID v4, 36 ký tự thuộc [0-9a-f-] — đúng định dạng
 * 8–100 ký tự [A-Za-z0-9._:-]. `crypto.randomUUID` chỉ có ở ngữ cảnh an toàn (https / localhost); môi trường chạy
 * http thuần (IP nội bộ) thì dựng từ `getRandomValues` thay vì ném TypeError làm hỏng việc ký.
 */
export function newIdempotencyKey(): string {
  if (typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  const b = crypto.getRandomValues(new Uint8Array(16));
  b[6] = (b[6] & 0x0f) | 0x40;
  b[8] = (b[8] & 0x3f) | 0x80;
  const hex = Array.from(b, (x) => x.toString(16).padStart(2, '0'));
  return `${hex.slice(0, 4).join('')}-${hex.slice(4, 6).join('')}-${hex.slice(6, 8).join('')}-${hex.slice(8, 10).join('')}-${hex.slice(10).join('')}`;
}
