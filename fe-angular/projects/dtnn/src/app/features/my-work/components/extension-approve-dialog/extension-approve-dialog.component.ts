import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { CmmButtonComponent } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import type { ExtensionDecision, ExtensionRequest } from '../../dto/my-work.dto';

/** Ý kiến phê duyệt — cùng giới hạn cột `DOC_EXTENSION_REQUEST.DECISION_COMMENT` (2000). */
const COMMENT_MAX_LENGTH = 2000;

/**
 * Popup "Phê duyệt gia hạn thực hiện" (quyet-dinh-xuat-giao-nhiem-vu.md §6.4): khối chỉ đọc (Đơn vị đề nghị · Ngày gửi ·
 * Gửi đến · Hạn đề xuất · Lý do), "Gia hạn thực hiện đến ngày" bắt buộc và phải sau hạn hiện tại, "Ý kiến phê duyệt"
 * bắt buộc khi Từ chối. Nút Hủy · Từ chối · Phê duyệt.
 */
@Component({
  selector: 'dtnn-extension-approve-dialog',
  standalone: true,
  imports: [TranslatePipe, DatePipe, CmmButtonComponent],
  templateUrl: './extension-approve-dialog.component.html',
  styleUrl: './extension-approve-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ExtensionApproveDialogComponent {
  readonly request = input.required<ExtensionRequest>();
  /** Đang gọi BE — khoá nút để không gửi hai lần. */
  readonly busy = input(false);

  readonly approved = output<ExtensionDecision>();
  readonly rejected = output<ExtensionDecision>();
  readonly closed = output<void>();

  readonly commentMaxLength = COMMENT_MAX_LENGTH;
  /** Ngày người dùng sửa; chưa sửa thì mặc định đúng hạn đã xin. */
  private readonly endDateEdited = signal<string | null>(null);
  readonly comment = signal('');

  readonly endDate = computed(() => this.endDateEdited() ?? this.request().proposedDate ?? '');
  /** Phải sau hạn hiện tại (so chuỗi ISO yyyy-MM-dd nên không lệch múi giờ). */
  readonly endDateValid = computed(() => {
    const end = this.endDate();
    const current = this.request().currentDeadline;
    return !!end && (!current || end > current);
  });
  readonly commentFilled = computed(() => this.comment().trim().length > 0);
  readonly canApprove = computed(() => !this.busy() && this.endDateValid());
  readonly canReject = computed(() => !this.busy() && this.commentFilled());

  handleOverlayMousedown(event: MouseEvent): void {
    if (event.target === event.currentTarget) {
      this.closed.emit();
    }
  }

  handleEndDateInput(event: Event): void {
    this.endDateEdited.set((event.target as HTMLInputElement).value);
  }

  handleCommentInput(event: Event): void {
    this.comment.set((event.target as HTMLTextAreaElement).value);
  }

  approve(): void {
    if (this.canApprove()) {
      this.approved.emit({ approvedEndDate: this.endDate(), comment: this.comment().trim() || null });
    }
  }

  reject(): void {
    if (this.canReject()) {
      this.rejected.emit({ approvedEndDate: null, comment: this.comment().trim() });
    }
  }
}
