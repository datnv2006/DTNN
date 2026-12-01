/**
 * Ô ngày giờ của chứng từ động (widget `DATETIME`, vd Thời gian giao nhận hàng của Biên bản giao nhận xuất —
 * bien-ban-giao-nhan.md:77,135). DOC_ATTR lưu chuỗi ISO `yyyy-MM-ddTHH:mm` (giờ địa phương, không múi giờ); ô nhập là
 * lịch có giờ hiển thị `dd/mm/yyyy hh:mm`.
 */

const pad = (n: number): string => String(n).padStart(2, '0');

/** Date → `yyyy-MM-ddTHH:mm` theo giờ địa phương (không đổi sang UTC để khỏi lệch ngày). */
export function toIsoDateTimeMinute(value: Date): string {
  return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())}T${pad(value.getHours())}:${pad(value.getMinutes())}`;
}

/**
 * Giá trị đã lưu → Date cho ô lịch. Nhận `yyyy-MM-ddTHH:mm[:ss]`, `yyyy-MM-dd` (bản ghi cũ chỉ có ngày ⇒ 00:00) và
 * `dd/MM/yyyy[ HH:mm]`; không đọc được thì `null` (ô để trống, không đoán).
 */
export function parseDateTimeValue(value: unknown): Date | null {
  if (value instanceof Date) {
    return Number.isNaN(value.getTime()) ? null : value;
  }
  if (typeof value !== 'string') {
    return null;
  }
  const text = value.trim();
  const iso = /^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2})(?::\d{2})?)?/.exec(text);
  const vn = /^(\d{2})\/(\d{2})\/(\d{4})(?:\s+(\d{2}):(\d{2}))?$/.exec(text);
  let parts: string[] | null = null;
  if (iso) {
    parts = [iso[1], iso[2], iso[3], iso[4], iso[5]];
  } else if (vn) {
    parts = [vn[3], vn[2], vn[1], vn[4], vn[5]];
  }
  if (!parts) {
    return null;
  }
  const [y, m, d, hh, mm] = [Number(parts[0]), Number(parts[1]), Number(parts[2]), Number(parts[3] ?? 0), Number(parts[4] ?? 0)];
  const date = new Date(y, m - 1, d, hh, mm);
  // new Date tự dồn ngày không có thật (31/02 → 03/03) — loại để không lưu sai ngày
  return date.getFullYear() === y && date.getMonth() === m - 1 && date.getDate() === d ? date : null;
}

/** `yyyy-MM-ddTHH:mm` (hoặc có giây) → `dd/MM/yyyy HH:mm` để hiện ở danh sách; không đúng dạng thì `null`. */
export function formatDateTimeDisplay(iso: string): string | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(iso);
  return m ? `${m[3]}/${m[2]}/${m[1]} ${m[4]}:${m[5]}` : null;
}

export const isDateTimeWidget = (widget: string | null | undefined): boolean => (widget ?? '').toUpperCase() === 'DATETIME';
