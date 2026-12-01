import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { CmmButtonComponent } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import type { FinishShortfall, ProcessTreeDirection } from '../../dto/process-tree.dto';

/** Lý do không nhập đủ — cùng giới hạn BE (`DocImportQuotaService.REASON_MAX_LENGTH`). */
const REASON_MAX_LENGTH = 1000;

/** Popup xác nhận node "Kết thúc nhập/xuất hàng" — nhập 2 nút, xuất 1 nút (nhánh chưa có chứng từ thì chỉ Đóng). */
@Component({
  selector: 'cdtnn-process-tree-end-dialog',
  standalone: true,
  imports: [TranslatePipe, DecimalPipe, CmmButtonComponent],
  templateUrl: './process-tree-end-dialog.component.html',
  styleUrl: './process-tree-end-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProcessTreeEndDialogComponent {
  readonly direction = input<ProcessTreeDirection>('import');
  /** Nhánh đủ điều kiện kết thúc (cây xuất bắt buộc đã có ít nhất một chứng từ). */
  readonly allowed = input(true);
  /** Tên QĐ/Chi cục của nhánh — dùng trong câu báo chưa đủ điều kiện. */
  readonly branchLabel = input('');
  /** Số chứng từ còn Chờ duyệt trong nhánh (cây xuất) — còn thì chưa kết thúc được, popup liệt kê. */
  readonly pending = input<string[]>([]);
  /**
   * Dòng lệch số lượng — nhập: mặt hàng thiếu chỉ tiêu; xuất: mặt hàng + ĐVT có SL thực xuất trên PXK Đã duyệt khác SL giao
   * (`quota` = giao, `imported` = đã xuất). Có thì bắt buộc Lý do; `null` = đang đối chiếu.
   */
  readonly shortfalls = input<FinishShortfall[] | null>([]);
  /** Chiều nhập: câu BE chặn Kết thúc (đối chiếu trước) — có thì chỉ báo câu này + Đóng. */
  readonly blockedReason = input<string | null>(null);

  /** Lý do không nhập đủ / lý do chênh lệch (chỉ gửi khi có dòng lệch). */
  readonly confirmed = output<string | null>();
  readonly closed = output<void>();

  readonly reasonMaxLength = REASON_MAX_LENGTH;
  readonly reason = signal('');
  readonly canConfirm = computed(() => {
    const shortfalls = this.shortfalls();
    if (shortfalls === null) {
      return false;
    }
    return shortfalls.length === 0 || this.reason().trim().length > 0;
  });

  handleOverlayMousedown(event: MouseEvent): void {
    if (event.target === event.currentTarget) {
      this.closed.emit();
    }
  }

  handleReasonInput(event: Event): void {
    this.reason.set((event.target as HTMLTextAreaElement).value);
  }

  /** Chênh lệch xuất = đã xuất − giao, có dấu ± (âm: xuất thiếu, dương: xuất thừa). */
  exportDiff(line: FinishShortfall): number {
    return line.imported - line.quota;
  }

  confirm(): void {
    if (!this.canConfirm()) {
      return;
    }
    const reason = this.reason().trim();
    this.confirmed.emit(this.shortfalls()?.length && reason ? reason : null);
  }
}
