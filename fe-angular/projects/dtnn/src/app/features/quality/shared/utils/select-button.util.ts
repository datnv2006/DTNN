import type { WritableSignal } from '@angular/core';

/**
 * `cmm-selectbutton` (PrimeNG SelectButton `allowEmpty` mặc định bật, core không mở ra) cho bấm lại nút đang chọn để
 * BỎ chọn — các thanh chọn cụm / nhóm loại hàng của QLCL luôn phải có đúng 1 nút chọn.
 *
 * Gọi khi `valueChange` trả rỗng: đưa giá trị hiển thị về rỗng (khớp trạng thái bên trong nút) rồi đặt lại lựa chọn cũ
 * ở nhịp sau — phải qua 1 lần vẽ với giá trị rỗng thì ràng buộc `[value]` mới thấy thay đổi để chọn lại.
 */
export function keepSelectButtonValue<T>(view: WritableSignal<T | null>, current: T): void {
  view.set(null);
  setTimeout(() => view.set(current));
}
