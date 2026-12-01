import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { TooltipModule } from 'primeng/tooltip';

/** `KHOÁ — Nhãn` / `MÃ – Tên`: gạch ngang dài hoặc ngắn, có khoảng trắng hai bên. */
const CODE_LABEL_SEPARATOR = /\s[—–]\s/;

/**
 * Một dòng chữ KHÔNG BAO GIỜ xuống dòng hay nới rộng ô chứa: quá chiều rộng thì cắt bằng "…", và
 * chỉ khi đang bị cắt mới hiện Tooltip với nội dung đầy đủ (chữ ngắn đủ chỗ thì không có tooltip
 * thừa).
 *
 * `codeLabel` dành cho chuỗi dạng `KHOÁ — Nhãn`: phần khoá in đậm để quét mắt nhanh, phần nhãn
 * bình thường. Chỉ đổi cách hiển thị — giá trị thật của lựa chọn không bị đụng tới.
 */
@Component({
  selector: 'cdtnn-truncated-text',
  standalone: true,
  imports: [TooltipModule],
  templateUrl: './truncated-text.component.html',
  styleUrl: './truncated-text.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TruncatedTextComponent {
  readonly text = input<string | null | undefined>('');
  readonly codeLabel = input(false);
  readonly tooltipPosition = input<'top' | 'bottom' | 'left' | 'right'>('top');

  protected readonly full = computed(() => this.text() ?? '');

  protected readonly parts = computed(() => {
    if (!this.codeLabel()) {
      return null;
    }
    const text = this.full();
    const match = CODE_LABEL_SEPARATOR.exec(text);
    if (!match) {
      return null;
    }
    return {
      code: text.slice(0, match.index),
      separator: match[0],
      name: text.slice(match.index + match[0].length),
    };
  });
}
