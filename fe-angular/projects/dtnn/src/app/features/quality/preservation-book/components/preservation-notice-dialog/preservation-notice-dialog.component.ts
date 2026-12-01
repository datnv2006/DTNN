import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { CmmButtonComponent, CmmHeadingDirective, CmmTextDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';

/** Một nhóm chỉ tiêu còn thiếu trong popup "Chưa thể ký số": tên nhóm + từng chỉ tiêu kèm lý do. */
export interface PreservationNoticeGroup {
  title: string;
  items: { name: string; reason: string }[];
}

/** Dữ liệu popup "Chưa thể ký số" của ghi chép bảo quản. */
export interface PreservationNoticeDialogData {
  /** Câu báo (đã dịch). */
  message: string;
  /** Danh sách theo nhóm (chỉ khi còn chỉ tiêu chưa hoàn tất). */
  groups?: PreservationNoticeGroup[];
}

/**
 * Popup **"Chưa thể ký số"** của popup Ghi chép bảo quản (So-bao-quan.md, nút Ký số ngay / Lưu ghi chép): một câu báo,
 * có thể kèm danh sách chỉ tiêu còn thiếu theo nhóm, một nút "Đã hiểu". Thay toast / chữ đỏ (tester TC_QLCL_STDBQ_0166,
 * 0206).
 */
@Component({
  selector: 'dtnn-preservation-notice-dialog',
  standalone: true,
  imports: [TranslatePipe, CmmButtonComponent, CmmHeadingDirective, CmmTextDirective],
  templateUrl: './preservation-notice-dialog.component.html',
  styleUrl: './preservation-notice-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationNoticeDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ??
    {}) as Partial<PreservationNoticeDialogData>;

  readonly message = this.data.message ?? '';
  readonly groups = this.data.groups ?? [];

  handleClose(): void {
    this.dialogRef.close();
  }
}
