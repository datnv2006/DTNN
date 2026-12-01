/**
 * Chuyển phần tử ở `from` sang vị trí `to` — MỘT hàm duy nhất cho mọi cách đổi thứ tự (nút ↑ ↓ lẫn
 * kéo-thả), để không có hai nhánh logic song song.
 *
 * Không đổi mảng gốc. Trả về CHÍNH mảng gốc (cùng tham chiếu) khi không có gì thay đổi — `from`/`to`
 * ngoài biên hoặc trùng nhau — để chỗ gọi nhận ra no-op bằng `===` mà không phải tạo state mới.
 */
export function moveItem<T>(items: readonly T[], from: number, to: number): readonly T[] {
  const inRange = (i: number): boolean => Number.isInteger(i) && i >= 0 && i < items.length;
  if (from === to || !inRange(from) || !inRange(to)) {
    return items;
  }
  const next = [...items];
  const [moved] = next.splice(from, 1);
  next.splice(to, 0, moved);
  return next;
}
