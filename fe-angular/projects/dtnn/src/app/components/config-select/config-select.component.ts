import {
  ChangeDetectionStrategy,
  Component,
  computed,
  forwardRef,
  inject,
  input,
  model,
  signal,
  ViewEncapsulation,
} from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';
import { CmmSelectComponent, type CmmSelectProps } from '@cdtnn-core/ui';
import { normalizeText } from '@components/process-tree/process-tree.util';
import { TranslateService } from '@ngx-translate/core';
import { scalarText } from '@utils/scalar-text';
import { TruncatedTextComponent } from '../truncated-text/truncated-text.component';

export interface ConfigSelectOption {
  value: unknown;
  label: string;
}

/**
 * Từ chừng này lựa chọn trở lên (đếm LỚN HƠN) thì tự bật ô tìm kiếm. Danh sách cố định 2–5 giá trị
 * (STRING/NUMBER, Có/Không…) không cần ô tìm — ép bật/tắt bằng input `searchable` khi cần.
 */
const SEARCHABLE_MIN_OPTIONS = 8;

/**
 * Render toàn bộ danh sách chỉ hợp lý với các danh mục nhỏ. Từ ngưỡng này, PrimeNG chỉ dựng các
 * option đang nằm trong viewport; điều này đặc biệt quan trọng với Từ điển trường có thể có hàng
 * trăm khoá và mỗi option còn chứa component hiển thị tooltip.
 */
const VIRTUAL_SCROLL_MIN_OPTIONS = 50;

/** Chiều cao mặc định của một `.p-select-option` theo theme hiện tại (PrimeNG cũng dùng 38px trong ví dụ). */
const VIRTUAL_SCROLL_ITEM_SIZE = 38;

const PANEL_MAX_HEIGHT = '320px';

/**
 * Chuỗi để lọc của một lựa chọn: nhãn gốc + khoá/mã + BẢN KHÔNG DẤU của nhãn. Gõ có dấu ("kiểm tra") khớp
 * phần nhãn gốc, gõ không dấu ("kiem tra") khớp phần không dấu; hoa/thường không phân biệt.
 *
 * Không dựa vào việc bỏ dấu sẵn có của PrimeNG (`removeAccents`) vì nó chỉ phủ bảng Latin-1 — "ế", "ả", "ụ",
 * "ơ"… của tiếng Việt không được bỏ nên "ket qua" không khớp "Kết quả".
 */
const searchText = (option: ConfigSelectOption): string => {
  const label = option.label ?? '';
  return `${label} ${scalarText(option.value)} ${normalizeText(label)}`;
};

const sameOptions = (a: readonly ConfigSelectOption[], b: readonly ConfigSelectOption[]): boolean =>
  a === b || (a.length === b.length && a.every((o, i) => o.value === b[i].value && o.label === b[i].label));

/**
 * Ô chọn dùng chung cho các popup cấu hình (bọc `cmm-select`, dùng được cả `[value]`/`(valueChange)`
 * lẫn `formControlName`). Gom MỘT chỗ các quy ước mà trước đây từng ô tự lo (hoặc không lo):
 *
 * - **Tìm kiếm** ngay khi gõ, không phân biệt hoa/thường và dấu tiếng Việt, khớp cả `label` lẫn
 *   `value` (khoá/mã). Ô tìm nằm cố định ở đầu panel, chỉ phần danh sách cuộn.
 * - **Panel không giãn theo chữ**: rộng bằng ô chọn (tối thiểu) hoặc một bề rộng cố định, có
 *   `max-width`; lựa chọn dài bị cắt "…" + tooltip, KHÔNG bao giờ xuống dòng.
 * - **Chiều cao tối đa** 320px, cuộn dọc trong panel (`cmm-select` mặc định để `scrollHeight` rỗng =
 *   không giới hạn → danh sách trăm dòng kéo gần hết màn hình).
 * - **Trạng thái** rỗng / đang tải / không có kết quả tìm kiếm có chữ rõ ràng.
 * - `codeLabel`: lựa chọn dạng `KHOÁ — Nhãn` thì khoá in đậm cho dễ quét.
 *
 * Panel vẫn gắn vào `<body>` (mặc định của `cmm-select`) nên không bị `overflow` của bảng/modal cắt.
 * Giá trị thật của lựa chọn (`value`) luôn nguyên vẹn; `dependsOn`/lọc theo cha… do chỗ dùng quyết
 * định như cũ — component này chỉ lo phần hiển thị và tìm kiếm.
 */
@Component({
  selector: 'cdtnn-config-select',
  standalone: true,
  imports: [CmmSelectComponent, TruncatedTextComponent],
  providers: [{ provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => ConfigSelectComponent), multi: true }],
  templateUrl: './config-select.component.html',
  styleUrl: './config-select.component.scss',
  encapsulation: ViewEncapsulation.None,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ConfigSelectComponent<T = unknown> implements ControlValueAccessor {
  private readonly translate = inject(TranslateService);

  /** `T` suy ra từ `[value]` ở chỗ dùng (vd `string`) để `(valueChange)` có kiểu rõ thay vì `any`. */
  readonly value = model<T>();
  readonly options = input<readonly ConfigSelectOption[]>([]);
  /** `undefined` = tự quyết theo số lựa chọn; `true`/`false` = ép bật/tắt. */
  readonly searchable = input<boolean | undefined>(undefined);
  readonly codeLabel = input(false);
  readonly showClear = input(false);
  readonly placeholder = input('');
  /** Đang nạp danh sách — hiện "Đang tải..." thay cho "Không có dữ liệu" trong panel. */
  readonly loading = input(false);
  readonly disabled = input(false);
  /** Forward labels to the focusable input rendered by PrimeNG, rather than the component host. */
  readonly inputId = input<string>();
  readonly ariaLabel = input<string>();
  readonly ariaLabelledBy = input<string>();

  private readonly formDisabled = signal(false);
  private onChangeFn: (value: unknown) => void = () => undefined;
  private onTouchedFn: () => void = () => undefined;

  /**
   * Chỗ gọi hay truyền `options` là kết quả HÀM trong template (mảng mới mỗi lần change detection).
   * So theo nội dung để `props` không dựng lại — nếu không, panel đang mở sẽ nhận danh sách "mới" liên tục.
   */
  private readonly stableOptions = computed(() => this.options(), { equal: sameOptions });

  private readonly isSearchable = computed(
    () => this.searchable() ?? this.stableOptions().length > SEARCHABLE_MIN_OPTIONS,
  );

  private readonly useVirtualScroll = computed(
    () => this.stableOptions().length > VIRTUAL_SCROLL_MIN_OPTIONS,
  );

  protected readonly props = computed<CmmSelectProps>(() => {
    const searchable = this.isSearchable();
    return {
      options: this.stableOptions().map((option) => ({ ...option, search: searchText(option) })),
      optionLabel: 'label',
      optionValue: 'value',
      fluid: true,
      placeholder: this.placeholder(),
      showClear: this.showClear(),
      disabled: this.disabled() || this.formDisabled(),
      inputId: this.inputId(),
      ariaLabel: this.ariaLabel(),
      ariaLabelledBy: this.ariaLabelledBy(),
      loading: this.loading(),
      filter: searchable,
      // Tìm trên chuỗi dựng sẵn `search` (nhãn + khoá/mã, kèm bản không dấu) — xem `searchText`.
      filterBy: 'search',
      filterPlaceholder: this.translate.instant('common.select.searchPlaceholder'),
      ariaFilterLabel: this.translate.instant('common.search'),
      // `cmm-select` chuyển thẳng các giá trị này sang p-select (undefined = false), nên phải bật tường minh.
      autofocusFilter: true,
      resetFilterOnHide: true,
      scrollHeight: PANEL_MAX_HEIGHT,
      // Không tạo hàng trăm option DOM ngay lúc click mở panel. PrimeNG vẫn lọc/tìm trên toàn bộ
      // `options`, nhưng chỉ render phần đang nhìn thấy và một vùng đệm nhỏ.
      virtualScroll: this.useVirtualScroll(),
      virtualScrollItemSize: VIRTUAL_SCROLL_ITEM_SIZE,
      panelStyleClass: searchable ? 'cdtnn-cfg-select-panel cdtnn-cfg-select-panel--wide' : 'cdtnn-cfg-select-panel',
    };
  });

  /** `cmm-select` không chuyển `emptyMessage`/`emptyFilterMessage` xuống p-select — chữ trạng thái đi qua template `#empty`/`#emptyfilter`. */
  protected readonly emptyText = computed(() =>
    this.translate.instant(this.loading() ? 'common.loading' : 'common.select.noData'),
  );
  protected readonly noResultsText = this.translate.instant('common.select.noResults');

  protected onInnerValueChange(value: unknown): void {
    this.value.set(value as T);
    this.onChangeFn(value);
  }

  protected onInnerBlur(): void {
    this.onTouchedFn();
  }

  writeValue(value: unknown): void {
    this.value.set(value as T);
  }

  registerOnChange(fn: (value: unknown) => void): void {
    this.onChangeFn = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouchedFn = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.formDisabled.set(isDisabled);
  }
}
