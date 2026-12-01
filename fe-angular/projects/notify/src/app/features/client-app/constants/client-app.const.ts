import type { StatusType } from '@cdtnn-core/ui';

/** Khoá `HttpContext` để interceptor bật/tắt BlockUI theo từng lời gọi. */
export const CLIENT_APP_REQUEST_ID = {
  SEARCH: 'notify-client-app-search',
  DETAIL: 'notify-client-app-detail',
  SAVE: 'notify-client-app-save',
  DELETE: 'notify-client-app-delete',
} as const;

export const CLIENT_APP_STATUS = { ACTIVE: 1, INACTIVE: 0 } as const;

export const CLIENT_APP_CHANNEL = { WEB: 'WEB', MOBILE: 'MOBILE' } as const;

/** Nhãn kênh — khoá i18n, dịch bằng pipe `translate` ở template / `instant()` ở option của select. */
export const CLIENT_APP_CHANNEL_LABEL_KEY: Record<string, string> = {
  WEB: 'notifyClientApp.channel.WEB',
  MOBILE: 'notifyClientApp.channel.MOBILE',
};

/** Rule §11.5: options 10/20/50/100 (bỏ 5 — chốt 28/10). */
export const CLIENT_APP_PAGE_SIZE_OPTIONS: { value: number; label: string }[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

/** Sort mặc định có TIE-BREAK theo `id` (Oracle DATE chỉ tới giây → lật trang trùng/bỏ dòng). */
export const CLIENT_APP_DEFAULT_SORT = { field: 'updatedAt', direction: 'DESC' } as const;

/** Độ dài theo cột DB `NTF_CLIENT_APP` / luật backend. */
export const CLIENT_APP_MAX_LENGTH = {
  appCode: 50,
  appName: 200,
  baseUrl: 500,
  keyword: 100,
} as const;

/** Mã ứng dụng: A-Z, 0-9, `_`; 2..50 ký tự. */
export const APP_CODE_PATTERN = /^[A-Z0-9_]{2,50}$/;

/**
 * Khớp luật backend (backend là nguồn chính).
 * MOBILE: `<scheme>://[prefix]` — chặn scheme http/https/javascript/data/file/vbscript/blob/intent;
 * prefix không bắt đầu/kết thúc bằng `/`, không có `?` `#` khoảng trắng `\`.
 */
const MOBILE_BLOCKED_SCHEME_PATTERN = /^(?:https?|javascript|data|file|vbscript|blob|intent):/i;
const MOBILE_URL_SHAPE_PATTERN = /^[a-z][a-z0-9+.-]*:\/\/([^/?#\s\\]([^?#\s\\]*[^/?#\s\\])?)?$/i;
/** Tách 2 regex (scheme bị chặn + hình dạng URL) cho đủ đơn giản; giữ giao diện `.test()` như RegExp. */
export const MOBILE_BASE_URL_PATTERN = {
  test: (value: string): boolean => !MOBILE_BLOCKED_SCHEME_PATTERN.test(value) && MOBILE_URL_SHAPE_PATTERN.test(value),
};
/** WEB: `http(s)://host[:port][/path]` — không query/fragment/userinfo/backslash, không `/` cuối. */
export const WEB_BASE_URL_PATTERN = /^https?:\/\/[^\s/?#@\\]+(\/[^\s?#\\]*[^\s/?#\\])?$/i;

/** Gợi ý ô Địa chỉ gốc theo kênh — là ví dụ URL nên để hằng, không đưa vào i18n. */
export const BASE_URL_PLACEHOLDER = {
  WEB: 'https://dtnn.vn/kho',
  MOBILE: 'dtnn://',
} as const;

/** Backend `MAX_CREDENTIAL_CHARS` = 20000; chặn sớm ở FE để khỏi đọc file lớn. */
export const CREDENTIAL_MAX_BYTES = 20_000;

export const CLIENT_APP_STATUS_META: Record<number, { label: string; status: StatusType }> = {
  1: { label: 'common.active', status: 'active' },
  0: { label: 'common.inactive', status: 'disabled' },
};
