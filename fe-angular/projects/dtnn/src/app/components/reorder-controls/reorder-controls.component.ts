import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ActionIconButtonComponent } from '../action-icon-button/action-icon-button.component';
import { DragHandleComponent } from '../drag-handle/drag-handle.component';

/**
 * Cụm đổi thứ tự của một hàng: tay nắm kéo-thả + nút ↑ + nút ↓. Cặp nút KHÔNG thay bằng kéo-thả —
 * chúng là đường chính xác từng bước và là đường bàn phím; kéo-thả là đường nhanh khi cần đi xa.
 *
 * Component chỉ phát sự kiện: ↑ ↓ gọi đúng các handler sẵn có của tab, còn thả chuột xử lý ở
 * `cdkDropListDropped` của danh sách — cả hai cùng đổ về `DocTypeConfigDraftStore.reorder`.
 *
 * Phải nằm trong phần tử `cdkDrag` (vì chứa `DragHandleComponent`).
 */
@Component({
  selector: 'cdtnn-reorder-controls',
  standalone: true,
  imports: [TranslatePipe, DragHandleComponent, ActionIconButtonComponent],
  templateUrl: './reorder-controls.component.html',
  styleUrl: './reorder-controls.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReorderControlsComponent {
  /** Vị trí hàng (0-based) và tổng số hàng — quyết định ↑ ở đầu / ↓ ở cuối bị khóa. */
  readonly index = input.required<number>();
  readonly count = input.required<number>();

  readonly moveUp = output<void>();
  readonly moveDown = output<void>();
}
