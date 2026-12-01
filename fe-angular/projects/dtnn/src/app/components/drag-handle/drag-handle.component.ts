import { CdkDragHandle } from '@angular/cdk/drag-drop';
import { ChangeDetectionStrategy, Component, viewChild } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { Tooltip, TooltipModule } from 'primeng/tooltip';

/**
 * Tay nắm kéo-thả (⋮⋮) — phải đặt BÊN TRONG phần tử `cdkDrag` của hàng. Nhờ có tay nắm, CDK chỉ bắt
 * đầu kéo khi bấm đúng vào đây: input/select/checkbox/nút trong hàng thao tác bình thường, không bị
 * tranh chấp giữa "bấm/bôi chữ" và "kéo".
 *
 * Chuột-only theo bản chất; đường dùng bàn phím/trình đọc màn hình là cặp nút ↑ ↓ (xem
 * `ReorderControlsComponent`), vì vậy tay nắm ẩn khỏi cây truy cập (`aria-hidden`).
 */
@Component({
  selector: 'cdtnn-drag-handle',
  standalone: true,
  imports: [CdkDragHandle, TooltipModule, TranslatePipe],
  templateUrl: './drag-handle.component.html',
  styleUrl: './drag-handle.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DragHandleComponent {
  private readonly tooltip = viewChild(Tooltip);

  /**
   * PrimeNG giữ tooltip đang mở khi CDK bắt đầu kéo vì con trỏ không phát `mouseleave` theo cách
   * thông thường. Đóng chủ động ngay lúc nhấn/kết thúc kéo để nội dung không bị treo trên màn hình.
   */
  hideTooltip(): void {
    this.tooltip()?.hide();
  }
}
