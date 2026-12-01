/** Phím khiến ô `input type=number` nhận dấu hoặc số mũ: "-", "+", "e", "E". */
const SIGN_KEYS = new Set(['-', '+', 'e', 'E']);

/**
 * Ô số chỉ nhận số không âm (vd Thời hạn bảo hành theo tháng): chặn ngay khi gõ các phím dấu / số mũ, thay vì để
 * ô nhận rồi mới báo lỗi (tester 21/10).
 *
 * @returns `true` khi đã chặn phím.
 */
export function blockSignKeys(event: KeyboardEvent): boolean {
  if (!SIGN_KEYS.has(event.key)) {
    return false;
  }
  event.preventDefault();
  return true;
}
