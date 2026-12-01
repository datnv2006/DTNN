/** mm:ss còn lại tới `expiresAt` (ISO); `null` khi không có hạn. Âm thì 00:00. */
export function formatCountdown(expiresAt: string | null | undefined, now: number): string | null {
  const end = expiresAt ? Date.parse(expiresAt) : Number.NaN;
  if (Number.isNaN(end)) {
    return null;
  }
  const total = Math.max(0, Math.ceil((end - now) / 1000));
  const mm = String(Math.floor(total / 60)).padStart(2, '0');
  const ss = String(total % 60).padStart(2, '0');
  return `${mm}:${ss}`;
}

/** Ngày dd/MM/yyyy theo giờ Việt Nam (UTC+7) từ chuỗi ISO UTC của server; sai định dạng thì ''. */
export function formatVnDate(iso: string | null | undefined): string {
  const time = iso ? Date.parse(iso) : Number.NaN;
  if (Number.isNaN(time)) {
    return '';
  }
  const d = new Date(time + 7 * 3600 * 1000);
  const dd = String(d.getUTCDate()).padStart(2, '0');
  const mm = String(d.getUTCMonth() + 1).padStart(2, '0');
  return `${dd}/${mm}/${d.getUTCFullYear()}`;
}
