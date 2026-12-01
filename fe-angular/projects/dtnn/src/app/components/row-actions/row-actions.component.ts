import { ChangeDetectionStrategy, Component, EventEmitter, inject, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CmmButtonComponent, CmmMenuComponent } from '@cdtnn-core/ui';
import { MenuItem } from 'primeng/api';
import { TooltipModule } from 'primeng/tooltip';

/** Một mục trong menu ⋮ của cột Thao tác. */
export interface RowActionMenuItem {
  /** Key i18n của nhãn. */
  labelKey: string;
  icon?: string;
  /** Mã chức năng để kiểm quyền; bỏ trống = luôn hiện. */
  permission?: string;
  /** Nghiệp vụ chưa cho phép -> hiện nhưng khóa, kèm tooltip nêu lý do (§11.8). */
  disabled?: boolean;
  /** Key i18n của lý do khóa. */
  disabledReasonKey?: string;
  /** Định danh trả về qua `menuAction`. */
  action: string;
}

/**
 * Cụm nút của cột **Thao tác** — dùng CHUNG cho mọi bảng danh sách
 * (Rule/frontend-angular.md §11.1).
 *
 * <p>Chốt: hiện trực tiếp đúng 3 nút theo thứ tự **Xem → Sửa → Xóa**; mọi thao tác còn lại
 * (Phê duyệt, Từ chối, Gửi duyệt, Nhân bản…) nằm trong menu **⋮**. Mất quyền với TẤT CẢ mục của
 * menu thì ẩn luôn nút mở menu.</p>
 *
 * <p>Ngoại lệ: `inlineKeys` kéo một vài mục của `menuItems` ra hiện thẳng cạnh 3 nút kia — dùng
 * khi dòng bị ẩn bớt nút chuẩn và thao tác thay thế cần nhìn thấy ngay (ví dụ dòng hết hiệu lực
 * ẩn Sửa/Xóa thì đẩy "Nhân bản" ra ngoài). Cùng cơ chế `inlineKeys` của prototype
 * `shared/list-page-common.js` → `buildListRowActionsHtml`.</p>
 *
 * <p><b>Trần cứng {@link maxInlineActions} = 3 nút inline.</b> Đếm CẢ nút chuẩn lẫn mục kéo ra
 * bằng `inlineKeys`; vượt trần thì mục thừa **tự rơi ngược vào ⋮** theo thứ tự khai. Nhờ vậy ô
 * Thao tác không bao giờ quá 3 nút + ⋮ = 4 nút — quy ước Rule §11.1. (Từ 25/09 `cdtnn-table` co
 * cột Thao tác theo số nút thật nên không còn bị cắt nút; trần giữ để mọi bảng cùng tối đa 4 nút.)</p>
 */
@Component({
  selector: 'cdtnn-row-actions',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CmmMenuComponent, TooltipModule],
  templateUrl: './row-actions.component.html',
  styleUrl: './row-actions.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RowActionsComponent {
  private readonly translate = inject(TranslateService);

  @Input() showView = false;
  @Input() showEdit = true;
  @Input() showDelete = true;

  /**
   * Xếp cụm nút từ mép trái ô thay vì căn giữa. Nút bị ẩn thì nút sau dồn lên sát nút trước (không chừa chỗ trống),
   * nên các dòng thiếu nút vẫn bắt đầu từ cùng một mép. Mặc định tắt: bảng khác vẫn căn giữa như cũ.
   */
  @Input() alignStart = false;

  /** Nghiệp vụ chặn — nút vẫn hiện nhưng khóa + tooltip. */
  @Input() editDisabled = false;
  @Input() deleteDisabled = false;
  @Input() editDisabledReasonKey = '';
  @Input() deleteDisabledReasonKey = '';

  /** Các thao tác phụ, gom vào menu ⋮. */
  @Input() menuItems: RowActionMenuItem[] = [];

  /**
   * `action` của những mục trong `menuItems` cần hiện **thẳng** ra cột Thao tác thay vì nằm
   * trong ⋮. Mặc định rỗng → mọi thứ vẫn vào menu như cũ.
   *
   * Truyền mảng hằng (tham chiếu ổn định) chứ đừng dựng mảng mới ngay trong template: getter
   * dưới đây tính lại mỗi lần change detection chạy qua.
   */
  @Input() inlineKeys: string[] = [];

  /**
   * Số nút hiện thẳng ra ô Thao tác (KHÔNG tính nút ⋮). Mặc định 3 — khớp bề rộng cột mà
   * `cdtnn-table` khoá. Mục vượt trần rơi ngược vào ⋮. Chỉ nới khi cột được nới theo.
   */
  @Input() maxInlineActions = 3;

  @Output() readonly view = new EventEmitter<void>();
  @Output() readonly edit = new EventEmitter<void>();
  @Output() readonly remove = new EventEmitter<void>();
  @Output() readonly menuAction = new EventEmitter<string>();

  /** Số nút chuẩn (Xem/Sửa/Xóa) đang hiện — chiếm chỗ trước mọi mục `inlineKeys`. */
  private get standardCount(): number {
    return (this.showView ? 1 : 0) + (this.showEdit ? 1 : 0) + (this.showDelete ? 1 : 0);
  }

  /** Chỗ còn lại cho `inlineKeys` sau khi nút chuẩn đã chiếm. */
  private get inlineBudget(): number {
    return Math.max(0, this.maxInlineActions - this.standardCount);
  }

  /**
   * Mục được kéo ra ngoài — giữ nguyên thứ tự khai trong `menuItems`, **cắt theo trần**.
   * Dòng ẩn Sửa/Xóa còn 1 nút chuẩn thì kéo được 2 mục; dòng đủ 3 nút chuẩn thì không kéo
   * được mục nào, `inlineKeys` bị bỏ qua hoàn toàn (cố ý — nút chuẩn ưu tiên hơn).
   */
  get inlineItems(): RowActionMenuItem[] {
    if (!this.inlineKeys.length) {
      return [];
    }
    return this.menuItems.filter((item) => this.inlineKeys.includes(item.action)).slice(0, this.inlineBudget);
  }

  /** Phần còn lại, vẫn nằm trong ⋮ — gồm cả mục `inlineKeys` bị trần đẩy ngược vào. */
  get overflowItems(): RowActionMenuItem[] {
    const inline = this.inlineItems;
    return inline.length ? this.menuItems.filter((item) => !inline.includes(item)) : this.menuItems;
  }

  /** Nguồn của lần dựng `primeMenuItems` gần nhất — so tham chiếu để biết có phải dựng lại không. */
  private cachedMenuSource?: RowActionMenuItem[];
  private cachedInlineKeys?: string[];
  /**
   * Trần và cờ nút chuẩn cũng quyết định `overflowItems`, nên phải nằm trong khóa cache —
   * thiếu thì dòng ẩn Sửa/Xóa dùng lại menu đã dựng cho dòng đủ nút, mục kéo ra hiện 2 lần.
   */
  private cachedBudgetKey?: string;
  private cachedPrimeMenuItems: MenuItem[] = [];

  /**
   * Menu của PrimeNG nhận `MenuItem` với nhãn đã dịch sẵn (không chạy pipe trong template).
   *
   * ⚠️ PHẢI giữ nguyên tham chiếu giữa các lượt change detection. Trả mảng mới mỗi lần thì `p-menu`
   * vẽ lại các mục ngay khi người dùng nhấn chuột (hover/focus kích change detection), cú click đầu
   * rơi vào phần tử vừa bị thay → phải bấm 2 lần mới chọn được (lỗi 2026-09-15, menu ⋮ màn Quản lý
   * bảo hành bảo dưỡng). Chỉ dựng lại khi `menuItems` / `inlineKeys` đổi tham chiếu — màn gọi nên
   * truyền mảng hằng theo trạng thái dòng.
   */
  get primeMenuItems(): MenuItem[] {
    const budgetKey = `${this.maxInlineActions}|${this.standardCount}`;
    if (
      this.cachedMenuSource !== this.menuItems ||
      this.cachedInlineKeys !== this.inlineKeys ||
      this.cachedBudgetKey !== budgetKey
    ) {
      this.cachedMenuSource = this.menuItems;
      this.cachedInlineKeys = this.inlineKeys;
      this.cachedBudgetKey = budgetKey;
      this.cachedPrimeMenuItems = this.overflowItems.map((item) => ({
        label: this.translate.instant(item.labelKey),
        icon: item.icon,
        disabled: item.disabled,
        command: () => this.menuAction.emit(item.action),
      }));
    }
    return this.cachedPrimeMenuItems;
  }

  /** Kéo hết mục ra ngoài thì không còn gì để mở → ẩn luôn nút ⋮. */
  get hasMenu(): boolean {
    return this.overflowItems.length > 0;
  }
}
