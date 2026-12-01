/**
 * Điều kiện nút của phiếu Xuất hàng theo serial (xuat-hang-theo-serial.md:115, checklist xuất hàng 9.5):
 * - **Lưu** mở khi đã chọn ít nhất 1 serial (lưu Dự thảo, bổ sung dần);
 * - **Lưu và gửi duyệt · Gửi duyệt** chỉ mở khi đã chọn ĐỦ số serial theo phiếu (vd 120 / 120).
 * Nút khóa thì rê chuột hiện lý do (câu đúng chữ md).
 */

export type SerialGateAction = 'save' | 'submit';

/**
 * Lý do khóa nút, `null` = mở. `required` là SL theo phiếu — chưa xác định được (phiếu chưa chọn) thì không chặn gửi duyệt
 * ở FE, BE vẫn kiểm khi gửi.
 */
export function serialGateReason(action: SerialGateAction, selected: number, required: number | null): string | null {
  if (action === 'save') {
    return selected >= 1 ? null : 'Chọn ít nhất 1 serial để lưu';
  }
  if (required === null || required <= 0) {
    return selected >= 1 ? null : 'Chọn ít nhất 1 serial để lưu';
  }
  return selected === required ? null : `Cần chọn đủ ${required} serial theo phiếu để gửi duyệt (đang chọn ${selected})`;
}
