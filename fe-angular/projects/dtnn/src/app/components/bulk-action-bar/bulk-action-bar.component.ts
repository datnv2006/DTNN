import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TranslatePipe } from '@ngx-translate/core';
import { CmmButtonComponent, CmmTextDirective } from '@cdtnn-core/ui';

/** Một nút trên thanh thao tác hàng loạt. */
export interface BulkAction {
  /** Key i18n của nhãn. */
  labelKey: string;
  icon?: string;
  severity?: 'primary' | 'secondary' | 'success' | 'danger' | 'warn' | 'info';
  outlined?: boolean;
  /** Định danh trả về qua `action`. */
  key: string;
}

/**
 * Thanh thao tác HÀNG LOẠT đặt NGOÀI bảng (Rule/frontend-angular.md §11.1).
 *
 * <p>Chốt: duyệt / từ chối hàng loạt phải làm ở đây, bật khi có dòng được tick
 * (`props.selectionMode` của `cdtnn-table`). **Cấm** làm duyệt hàng loạt bằng cách bấm từng
 * dòng trong bảng.</p>
 */
@Component({
  selector: 'cdtnn-bulk-action-bar',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CmmTextDirective],
  templateUrl: './bulk-action-bar.component.html',
  styleUrl: './bulk-action-bar.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BulkActionBarComponent {
  /** Số dòng đang được tick; 0 = ẩn thanh. */
  @Input() selectedCount = 0;

  @Input() actions: BulkAction[] = [];

  /** Khóa i18n của nhãn đếm (`{{count}}`); mặc định "Đã chọn N dòng". */
  @Input() countKey = 'common.selectedCount';

  @Output() readonly action = new EventEmitter<string>();
  @Output() readonly clearSelection = new EventEmitter<void>();

  get visible(): boolean {
    return this.selectedCount > 0 && this.actions.length > 0;
  }
}
