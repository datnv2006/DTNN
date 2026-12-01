import { FormGroup } from '@angular/forms';

/**
 * Cắt khoảng trắng đầu/cuối của mọi ô **chuỗi** trong form, ghi ngược lên chính ô đó.
 *
 * Dùng ngay trước khi bấm Tìm kiếm: gõ `"  KG "` thì gửi `"KG"` và ô cũng hiện `"KG"` — người
 * dùng thấy đúng điều kiện đang lọc. Ô select/số/null giữ nguyên.
 *
 * `emitEvent: false` để không bắn `valueChanges` (tránh kích hoạt lại các luồng tìm theo gõ phím);
 * giá trị vẫn được đẩy xuống view như `setValue` thường.
 */
export function trimStringControls(form: FormGroup): void {
  for (const control of Object.values(form.controls)) {
    const value = control.value;
    if (typeof value === 'string' && value !== value.trim()) {
      control.setValue(value.trim(), { emitEvent: false });
    }
  }
}
