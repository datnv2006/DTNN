import type { AuditClientApp } from '../../audit-client-app/dto/audit-client-app.dto';

/** Hiện khi bản ghi log chưa gắn app nào (dữ liệu cũ trước khi có danh mục app). */
export const AUDIT_APP_EMPTY_LABEL = '—';

/**
 * Tên app theo mã để hiện ở lưới/popup: có trong danh mục → `appName`; mã lạ (chưa khai/đã bị xoá khỏi
 * danh mục) → hiện nguyên mã; null/rỗng → `—`. Danh mục có thể chưa nạp xong lúc lưới đã có dữ liệu,
 * khi đó cũng rơi về mã — không bao giờ để ô trống.
 */
export function resolveAppName(apps: readonly AuditClientApp[], appCode?: string | null): string {
  if (!appCode) {
    return AUDIT_APP_EMPTY_LABEL;
  }
  return apps.find((a) => a.appCode === appCode)?.appName || appCode;
}

/** Option dropdown "Ứng dụng": nhãn `appCode - appName`, gồm cả app ngừng dùng (log cũ vẫn thuộc app đó). */
export function toAppFilterOptions(apps: readonly AuditClientApp[]): { label: string; value: string }[] {
  return apps.map((a) => ({ label: `${a.appCode} - ${a.appName}`, value: a.appCode }));
}
