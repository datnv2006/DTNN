import { computed, type Signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import type { TranslateService } from '@ngx-translate/core';

export interface TranslatedOption<T> {
  value: T;
  label: string;
}

/**
 * Lựa chọn của ô chọn có nhãn lấy từ file ngôn ngữ — CẬP NHẬT khi bản dịch nạp xong hoặc đổi ngôn ngữ.
 *
 * Không dùng `translate.instant()` trong field initializer: nó chỉ chạy một lần lúc tạo đối tượng,
 * file ngôn ngữ chưa tải xong thì trả về chính cái key (`endpointConfig.type.internalLookup`) và
 * kết quả bị đóng băng — đúng lỗi tester thấy ở ô lọc Loại / Trạng thái. `stream` phát lại mỗi
 * khi bản dịch đổi; nhãn không phải key (vd "Basic") thì giữ nguyên chữ.
 *
 * Phải gọi trong injection context (field initializer của component / service).
 */
export function translatedOptions<T>(
  translate: TranslateService,
  options: readonly TranslatedOption<T>[],
): Signal<TranslatedOption<T>[]> {
  const labels = toSignal(translate.stream(options.map((option) => option.label)), {
    initialValue: {} as Record<string, string>,
  });
  return computed(() =>
    options.map((option) => ({ value: option.value, label: labels()?.[option.label] ?? option.label })),
  );
}
