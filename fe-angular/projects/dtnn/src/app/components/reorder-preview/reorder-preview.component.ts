import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/**
 * Hình "bóng" đi theo chuột khi kéo một hàng (dùng trong `*cdkDragPreview`). Cố ý gọn thay vì nhân
 * bản nguyên hàng bảng: bản sao `<tr>` đặt ngoài `<table>` mất hết độ rộng cột nên méo hình, còn
 * hàng nhiều ô input/select thì quá nặng để vẽ lại theo từng nhịp chuột.
 */
@Component({
  selector: 'cdtnn-reorder-preview',
  standalone: true,
  templateUrl: './reorder-preview.component.html',
  styleUrl: './reorder-preview.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReorderPreviewComponent {
  /** Vị trí hiện tại của hàng (0-based) — hiển thị là STT 1-based. */
  readonly index = input.required<number>();
  readonly text = input('');
}
