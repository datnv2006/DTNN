import { type Observable, of, switchMap, take } from 'rxjs';

/**
 * Mở hộp nhập bắt buộc (lý do Từ chối / Hủy, mã PIN). Hộp dùng chung trả `''` khi nhập toàn khoảng trắng ⇒ báo qua
 * `onBlank` rồi mở lại; người dùng đóng hộp thì trả `null`.
 */
export function openRequiredTextDialog(
  open: () => Observable<unknown>,
  onBlank: () => void,
): Observable<string | null> {
  return open().pipe(
    take(1),
    switchMap((value) => {
      if (value === null || value === undefined) {
        return of(null);
      }
      const text = String(value).trim();
      if (text) {
        return of(text);
      }
      onBlank();
      return openRequiredTextDialog(open, onBlank);
    }),
  );
}
