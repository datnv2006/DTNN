import { TranslateService } from '@ngx-translate/core';

/**
 * Cầu nối i18n cho phần **preact** của properties-panel.
 *
 * Vì sao cần: panel thuộc tính bên phải là `@bpmn-io/properties-panel` — preact, nằm NGOÀI cây
 * Angular, nên không inject được `TranslateService` và không dùng được pipe `| translate`.
 * Component modeler nạp service vào đây một lần khi khởi tạo, các entry preact gọi {@link dt}.
 *
 * Bản gốc React giải quyết đúng cùng cách: `import { i18n } from '@/i18n'` rồi gọi `i18n.t(key)`.
 *
 * Chưa nạp (vd unit test dựng entry trực tiếp) → trả về nguyên key thay vì ném lỗi, giống hành vi
 * "thiếu key thì trả key" của ngx-translate.
 */
let translate: TranslateService | null = null;

export function setDesignerTranslate(service: TranslateService): void {
  translate = service;
}

/** Dịch 1 key. Dùng trong code preact; code Angular dùng pipe `| translate` như bình thường. */
export function dt(key: string, params?: Record<string, unknown>): string {
  if (!translate) {
    return key;
  }
  return translate.instant(key, params);
}
