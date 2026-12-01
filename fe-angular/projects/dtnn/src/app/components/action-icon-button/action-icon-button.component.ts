import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { CmmButtonComponent } from '@cdtnn-core/ui';
import { TooltipModule } from 'primeng/tooltip';

/**
 * Nút chỉ có icon (Thêm/Xóa/Lên/Xuống/Cấu hình…). Một `label` duy nhất vừa là `aria-label` vừa là
 * Tooltip, nên nút icon trần không còn tình trạng "bấm cái gì đây" — và không còn chỗ nào quên một
 * trong hai.
 *
 * Nút `disabled` vẫn hiện tooltip (tooltip gắn ở phần tử bọc, không phải trên `<button>` bị khóa).
 */
@Component({
  selector: 'cdtnn-action-icon-button',
  standalone: true,
  imports: [CmmButtonComponent, TooltipModule],
  templateUrl: './action-icon-button.component.html',
  styleUrl: './action-icon-button.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ActionIconButtonComponent {
  readonly icon = input.required<string>();
  /** Chữ đã dịch — dùng cho cả tooltip lẫn `aria-label`. */
  readonly label = input.required<string>();
  readonly severity = input<'danger' | 'secondary' | null>(null);
  readonly disabled = input(false);
  readonly pressed = output<void>();
}
