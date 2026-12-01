import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { CmmButtonComponent, CmmHeadingDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';

/** Dữ liệu popup "Thông báo". */
export interface QualityNoticeDialogData {
  /** Câu báo (đã dịch). */
  message: string;
}

/**
 * Popup **"Thông báo"** của phân hệ chất lượng: một câu báo + nút OK — dùng cho lỗi validate form mà đặc tả yêu cầu hiện
 * bằng popup chứ không phải toast (VD bao-hanh-vt-tb.md "Validate": "các lỗi còn lại hiện ở popup Thông báo (nút OK)").
 */
@Component({
  selector: 'dtnn-quality-notice-dialog',
  standalone: true,
  imports: [TranslatePipe, CmmButtonComponent, CmmHeadingDirective],
  templateUrl: './quality-notice-dialog.component.html',
  styleUrl: './quality-notice-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class QualityNoticeDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ??
    {}) as Partial<QualityNoticeDialogData>;

  readonly message = this.data.message ?? '';

  handleClose(): void {
    this.dialogRef.close();
  }
}
