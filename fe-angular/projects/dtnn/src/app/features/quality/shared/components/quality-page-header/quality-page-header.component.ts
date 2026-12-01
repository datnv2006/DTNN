import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { CmmHeadingDirective } from '@cdtnn-core/ui';

/**
 * Đầu trang chi tiết của phân hệ Quản lý chất lượng — nút quay lại + tiêu đề + chỗ đặt nút thao tác.
 *
 * Dựng theo khối `.detail-header` của prototype (`<button class="page-nav-back">` + tiêu đề bên
 * trái, cụm nút Hủy/Lưu bên phải) nhưng vẽ bằng bộ UI hiện tại của app, không port CSS mockup.
 *
 * Nút thao tác truyền vào qua `<ng-content>` để mỗi màn tự quyết định (Lưu · Hủy · Sửa · Xóa · …).
 */
@Component({
  selector: 'dtnn-quality-page-header',
  standalone: true,
  imports: [CommonModule, CmmHeadingDirective],
  template: `
    <div class="quality-page-header">
      <div class="quality-page-header__title-row">
        <button
          type="button"
          class="quality-page-header__back"
          [attr.aria-label]="backLabel"
          [title]="backLabel"
          (click)="back.emit()"
        >
          <i class="pi pi-angle-double-left"></i>
        </button>
        <h4 cmmHeading class="quality-page-header__title">{{ title }}</h4>
        <!-- Tùy chọn: badge trạng thái cạnh tiêu đề (prototype #detailStatusTag); màn không truyền thì trống. -->
        <ng-content select="[headerBadge], [quality-page-header-badge]"></ng-content>
      </div>

      <div class="quality-page-header__actions">
        <ng-content></ng-content>
      </div>
    </div>
  `,
  styleUrl: './quality-page-header.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class QualityPageHeaderComponent {
  @Input({ required: true }) title = '';

  /** Nhãn tooltip nút quay lại — mặc định theo prototype. */
  @Input() backLabel = 'Quay lại danh sách';

  @Output() readonly back = new EventEmitter<void>();
}
