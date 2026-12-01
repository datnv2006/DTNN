import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { CmmButtonComponent, CmmEllipsisDirective, CmmSelectComponent, type CmmSelectProps } from '@cdtnn-core/ui';
import type { ProcessOption } from '@core/services/process-option.service';
import { TooltipModule } from 'primeng/tooltip';

/**
 * 2 ô chọn của màn quy trình nhập/xuất — component HIỂN THỊ thuần, mọi trạng thái do màn cha giữ.
 *
 * - Nhập hàng (direction === 'import'): Giao diện nút pill/chip hiện đại theo thiết kế mới.
 * - Xuất hàng (direction === 'export'): Giao diện dropdown select dạng thẻ cũ nguyên bản.
 * - Loại hàng: nhóm hàng của mục menu (`AP_DOMAIN` TYPE `{MENU_CODE}_CATEGORY_CODE`); không có lựa chọn thì ẩn cả ô.
 * - Hình thức: `AP_DOMAIN` TYPE `{MENU_CODE}_METHOD_{mã nhóm}` — đổi loại hàng là đổi bộ hình thức; không có thì ẩn.
 *   `methodHints` (mã hình thức → chú giải) hiện khi rê chuột lên hình thức đó, ở cả pill, mục trong danh sách xổ
 *   lẫn ô đang chọn; hình thức không có chú giải thì giữ nguyên hành vi cũ.
 */
@Component({
  selector: 'app-process-context-bar',
  standalone: true,
  imports: [CmmSelectComponent, CmmButtonComponent, CmmEllipsisDirective, TooltipModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (direction() === 'import') {
      <div class="bg-white border-b border-gray-200 px-6 py-3 flex flex-col gap-3">
        @if (goodsOptions().length) {
        <!-- LOẠI HÀNG -->
        <div class="flex items-start gap-4">
          <span class="text-xs font-semibold text-gray-500 uppercase tracking-wider min-w-[90px] pt-1.5 select-none">
            LOẠI HÀNG
          </span>
          <div class="flex flex-wrap gap-2.5 items-center flex-1">
            @for (o of goodsOptions(); track o.value) {
              <cmm-button
                type="button"
                size="small"
                [rounded]="true"
                [outlined]="o.value !== goods()"
                [severity]="o.value === goods() ? 'primary' : 'secondary'"
                [label]="o.label"
                [attr.aria-pressed]="o.value === goods()"
                (onClick)="goodsChange.emit(o.value)"
              ></cmm-button>
            }
          </div>
        </div>
        }

        @if (showMethod() && methodOptions().length) {
        <!-- HÌNH THỨC -->
        <div class="flex items-start gap-4">
          <span class="text-xs font-semibold text-gray-500 uppercase tracking-wider min-w-[90px] pt-1.5 select-none">
            HÌNH THỨC
          </span>
          <div class="flex flex-wrap gap-2.5 items-center flex-1">
            @for (o of methodOptions(); track o.value) {
              <span class="inline-flex" [pTooltip]="hintOf(o.value)" tooltipPosition="bottom">
                <cmm-button
                  type="button"
                  size="small"
                  [rounded]="true"
                  [outlined]="o.value !== method()"
                  [severity]="o.value === method() ? 'primary' : 'secondary'"
                  [label]="o.label"
                  [attr.aria-pressed]="o.value === method()"
                  (onClick)="methodChange.emit(o.value)"
                ></cmm-button>
              </span>
            }
          </div>
        </div>
        }

        @if (warning()) {
          <div class="text-xs px-3 py-2 rounded-md bg-amber-50 text-amber-800 border border-amber-200 mt-0.5">
            <i class="pi pi-exclamation-triangle mr-1 text-[10px]"></i>{{ warning() }}
          </div>
        }
      </div>
    } @else {
      <!-- GIAO DIỆN CŨ NGUYÊN BẢN CỦA XUẤT HÀNG -->
      <div class="bg-white border-b border-gray-200 px-6 py-3 flex flex-col gap-3">
        <span class="text-[#CB2127] text-base font-bold">{{ title() }}</span>
        <div class="grid grid-cols-1 md:grid-cols-2 gap-6">
          @if (goodsOptions().length) {
          <label class="flex flex-col gap-1.5 text-[13px] font-medium text-gray-700">
            Loại hàng
            <cmm-select [value]="goods()" (valueChange)="goodsChange.emit($event || null)" [props]="goodsProps()" />
          </label>
          }
          @if (showMethod() && methodOptions().length) {
          <label class="flex flex-col gap-1.5 text-[13px] font-medium text-gray-700">
            Hình thức
            <cmm-select [value]="method()" (valueChange)="methodChange.emit($event || null)" [props]="methodProps()">
              <ng-template #item let-item>
                <p
                  [pTooltip]="tooltipOf(item)"
                  tooltipPosition="bottom"
                  cmmEllipsis
                  [appEllipsis]="true"
                  class="cmm-select-option"
                >
                  {{ item.label }}
                </p>
              </ng-template>
              <ng-template #selecteditem let-item>
                <span [pTooltip]="tooltipOf(item)" tooltipPosition="bottom" cmmEllipsis [appEllipsis]="true">
                  {{ item.label }}
                </span>
              </ng-template>
            </cmm-select>
          </label>
          }
        </div>
        @if (warning()) {
          <div class="text-xs px-3 py-2 rounded-md bg-amber-50 text-amber-800 border border-amber-200">
            {{ warning() }}
          </div>
        }
      </div>
    }
  `,
})
export class ProcessContextBarComponent {
  readonly direction = input<'import' | 'export'>('import');
  readonly title = input<string>('');
  readonly goodsOptions = input<ProcessOption[]>([]);
  readonly methodOptions = input<ProcessOption[]>([]);
  /** `false` ⇒ ẩn hàng HÌNH THỨC — màn chỉ cần chọn Loại hàng (vd Thẻ kho). Ô nào không có lựa chọn thì tự ẩn. */
  readonly showMethod = input<boolean>(true);
  readonly goods = input<string | null>(null);
  readonly method = input<string | null>(null);
  readonly warning = input<string | null>(null);
  /** Mã hình thức → chú giải hiện khi rê chuột (vd *Xuất khác* kèm đủ lý do xuất). */
  readonly methodHints = input<Record<string, string>>({});

  readonly goodsChange = output<string | null>();
  readonly methodChange = output<string | null>();

  protected readonly goodsProps = computed(() => selectProps(this.goodsOptions()));
  protected readonly methodProps = computed(() => selectProps(this.methodOptions()));

  /** Chú giải của 1 hình thức; `undefined` nếu không có (PrimeNG không hiện tooltip khi nội dung rỗng). */
  protected hintOf(value: string): string | undefined {
    return this.methodHints()[value];
  }

  /** Chú giải cho mục/ô đang chọn của `cmm-select`: có chú giải riêng thì dùng, không thì hiện lại nhãn (như mặc định của core). */
  protected tooltipOf(item: ProcessOption): string {
    return this.hintOf(item.value) ?? item.label;
  }
}

/** Props `cmm-select` cho 2 ô chọn: tự cuộn trong panel (core mặc định không giới hạn chiều cao), khoá khi chưa có lựa chọn. */
function selectProps(options: ProcessOption[]): CmmSelectProps {
  return {
    options,
    optionLabel: 'label',
    optionValue: 'value',
    fluid: true,
    filter: options.length > 8,
    scrollHeight: '320px',
    placeholder: '-- Chọn --',
  };
}
