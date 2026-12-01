/**
 * Sắc thái hiển thị của một lựa chọn: nguồn SQL của ô khai thêm cột `TONE` (cùng kiểu cột tuỳ chọn SELECT_GROUP /
 * DESCRIPTION), vd ô Kết luận tự tính `CASE R WHEN '0' THEN 'SUCCESS' ELSE 'DANGER' END TONE` ⇒ Đạt chữ xanh, Không đạt
 * chữ đỏ. Chỉ nhận các giá trị dưới đây (tên theo severity của PrimeNG) — cấu hình không chèn được class tuỳ ý.
 */
const TONE_TEXT_CLASS: Readonly<Record<string, string>> = {
  SUCCESS: 'text-green-600 font-semibold',
  DANGER: 'text-red-600 font-semibold',
  WARN: 'text-orange-500 font-semibold',
  INFO: 'text-blue-600',
};

/** Class màu chữ theo `TONE`; `''` khi không khai hoặc giá trị lạ (giữ màu mặc định của ô). */
export function toneTextClass(tone: string | null | undefined): string {
  return TONE_TEXT_CLASS[String(tone ?? '').trim().toUpperCase()] ?? '';
}
