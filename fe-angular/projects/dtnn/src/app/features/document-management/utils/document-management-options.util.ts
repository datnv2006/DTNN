import { computed, type Signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import type { TranslateService } from '@ngx-translate/core';
import {
  DOCUMENT_MANAGEMENT_STATUS_META,
  type DocumentManagementOption,
  NHAP_XUAT,
} from '../constants/document-management.const';

export interface DocumentManagementLabelItem {
  value: string;
  labelKey: string;
}

export const NHAP_XUAT_ITEMS: readonly DocumentManagementLabelItem[] = [
  { value: NHAP_XUAT.NHAP, labelKey: 'documentManagement.nhapXuat.nhap' },
  { value: NHAP_XUAT.XUAT, labelKey: 'documentManagement.nhapXuat.xuat' },
];

export const TRANG_THAI_ITEMS: readonly DocumentManagementLabelItem[] = Object.entries(
  DOCUMENT_MANAGEMENT_STATUS_META,
).map(([value, meta]) => ({ value, labelKey: meta.labelKey }));

/**
 * Option có nhãn lấy từ i18n. `translate.stream` chờ từ điển nạp xong rồi mới phát, nên không rơi
 * về chính key như `instant` gọi quá sớm. **Phải gọi trong injection context** (dùng `toSignal`).
 */
export const translatedOptions = (
  translate: TranslateService,
  items: readonly DocumentManagementLabelItem[],
): Signal<DocumentManagementOption[]> => {
  const labels = toSignal(translate.stream(items.map((i) => i.labelKey)), {
    initialValue: {} as Record<string, string>,
  });
  return computed(() => items.map((i) => ({ value: i.value, label: labels()[i.labelKey] ?? '' })));
};
