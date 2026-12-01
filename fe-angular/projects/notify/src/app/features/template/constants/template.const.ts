import type { StatusType } from '@cdtnn-core/ui';

/** Khoá `HttpContext` để interceptor bật/tắt BlockUI theo từng lời gọi. */
export const TEMPLATE_REQUEST_ID = {
  SEARCH: 'notify-template-search',
  DETAIL: 'notify-template-detail',
  SAVE: 'notify-template-save',
  DELETE: 'notify-template-delete',
  /** Preview gọi liên tục khi người dùng gõ — KHÔNG được bật loading, sẽ nhấp nháy cả trang. */
  PREVIEW: 'notify-template-preview-silent',
} as const;

export const TEMPLATE_STATUS = { ACTIVE: 1, INACTIVE: 0 } as const;

/** Rule §11.5: options 10/20/50/100 (bỏ 5 — chốt 28/10). `cdtnn-paginator` nhận `{value,label}[]`. */
export const TEMPLATE_PAGE_SIZE_OPTIONS: { value: number; label: string }[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

/**
 * Sort mặc định — server-side, có TIE-BREAK theo `id`.
 *
 * Oracle `DATE` chỉ tới giây nên nhiều dòng cùng `UPDATED_AT`; thiếu tie-break là thứ tự nhảy
 * giữa các lần gọi → lật trang bị trùng dòng / bỏ dòng.
 */
export const TEMPLATE_DEFAULT_SORT = { field: 'updatedAt', direction: 'DESC' } as const;

/** Độ dài tối đa — lấy theo đúng cột DB `NTF_TEMPLATE`, không phải trần UI. */
export const TEMPLATE_MAX_LENGTH = {
  orgUnitCode: 50,
  moduleCode: 50,
  channelCode: 20,
  eventCode: 100,
  senderCode: 100,
  titleTemplate: 1000,
  linkTemplate: 1000,
} as const;

/** Gợi ý ô "Đường dẫn mở màn" theo kênh — là mã mẫu FreeMarker nên để hằng, không đưa vào i18n. */
// biome-ignore lint/suspicious/noTemplateCurlyInString: chuỗi gợi ý FreeMarker, cố ý không phải template literal
export const LINK_PLACEHOLDER_WEB = '/document-dynamic/${direction}/${docHeaderId}';
// biome-ignore lint/suspicious/noTemplateCurlyInString: chuỗi gợi ý FreeMarker, cố ý không phải template literal
export const LINK_PLACEHOLDER_MOBILE = 'dtnn://doc/${docHeaderId}';

export const CHANNEL_WEB = 'WEB';
export const CHANNEL_MOBILE = 'MOBILE';

/** `CK_NTF_TEMPLATE_2 CHECK (CONTENT_TYPE IN ('HTML','TEXT'))` — chặn ở FE để không nhận ORA-02290. */
export const CONTENT_TYPE_OPTIONS: { label: string; value: string }[] = [
  { label: 'HTML', value: 'HTML' },
  { label: 'TEXT', value: 'TEXT' },
];

/** Kênh SMS không có tiêu đề — backend cũng chặn (`notifyTemplate.validation.title.smsNotAllowed`). */
export const CHANNEL_SMS = 'SMS';

/** Chỉ kênh SMS mới chọn được gateway; 3 kênh kia chỉ có MỘT đường gửi, cấu hình ở backend.yml. */
export const CHANNEL_NEEDS_SENDER: string[] = [CHANNEL_SMS];

export const TEMPLATE_STATUS_META: Record<number, { label: string; status: StatusType }> = {
  1: { label: 'common.active', status: 'active' },
  0: { label: 'common.inactive', status: 'disabled' },
};

export const TEMPLATE_DEFAULT_RETRY = 3;
/** Khớp mặc định backend (NotifyRetryPolicy.DEFAULT_INTERVAL_SEC). */
export const TEMPLATE_DEFAULT_RETRY_INTERVAL_SEC = 60;
