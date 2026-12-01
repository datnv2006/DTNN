import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { CmmButtonComponent, CmmHeadingDirective } from '@cdtnn-core/ui';

/**
 * Đầu trang chi tiết của màn Sổ theo dõi thẻ kho — nút quay lại + tiêu đề + chỗ đặt nút thao tác.
 *
 * Dựng theo khối `.detail-header` của prototype (nút `.page-nav-back` + tiêu đề bên
 * trái, cụm nút Hủy/Lưu bên phải) nhưng vẽ bằng bộ UI hiện tại của app, không port CSS mockup.
 *
 * Nút thao tác truyền vào qua `<ng-content>` để mỗi màn tự quyết định (Lưu · Hủy · Sửa · Xóa · …).
 */
@Component({
  selector: 'dtnn-stock-card-page-header',
  standalone: true,
  imports: [CommonModule, CmmHeadingDirective, CmmButtonComponent],
  template: `
    <div class="stock-card-page-header">
      <div class="stock-card-page-header__title-row">
        <cmm-button
          type="button"
          severity="secondary"
          [outlined]="true"
          icon="pi pi-angle-double-left"
          [ariaLabel]="backLabel"
          [attr.title]="backLabel"
          (onClick)="back.emit()"
        ></cmm-button>
        <h4 cmmHeading class="stock-card-page-header__title">{{ title }}</h4>
        <!-- Tùy chọn: badge trạng thái cạnh tiêu đề (prototype #detailStatusTag); màn không truyền thì trống. -->
        <ng-content select="[headerBadge], [stock-card-page-header-badge]"></ng-content>
      </div>

      <div class="stock-card-page-header__actions">
        <ng-content></ng-content>
      </div>
    </div>
  `,
  styleUrl: './stock-card-page-header.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockCardPageHeaderComponent {
  @Input({ required: true }) title = '';

  /** Nhãn tooltip nút quay lại — mặc định theo prototype. */
  @Input() backLabel = 'Quay lại danh sách';

  @Output() readonly back = new EventEmitter<void>();
}
