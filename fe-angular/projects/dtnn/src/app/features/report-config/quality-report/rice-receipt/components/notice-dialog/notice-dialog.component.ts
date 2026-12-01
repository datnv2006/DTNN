import { afterNextRender, ChangeDetectionStrategy, Component, ElementRef, inject, viewChild } from '@angular/core';
import { CmmButtonComponent, CmmHeadingDirective, CmmTextDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';

/** Dữ liệu truyền vào popup Thông báo. */
export interface NoticeDialogData {
  /** Khóa từ điển hoặc nguyên văn thông báo của backend (pipe `translate` trả nguyên chuỗi nếu không phải khóa). */
  message: string;
}

/**
 * Popup "Thông báo" của màn Báo cáo chất lượng gạo nhập kho (theo demo): biểu tượng cảnh báo tròn ở giữa, tiêu đề và
 * nội dung căn giữa, một nút Đóng. Dùng cho lỗi kiểm tra khi Xem / Xuất / Lập: thiếu Thời gian, Đợt nhập, chưa có dữ
 * liệu đã ký, trùng báo cáo.
 *
 * Thư viện chung không có hộp thông báo bố cục căn giữa (`DialogConfirmComponent` preset dtnn_v1 đặt tiêu đề bên trái,
 * biểu tượng `CDTNNBaseDialogIcon` không được export) nên popup ghép từ phần dùng chung: `CommonDialogService` mở,
 * `cmm-button`, `cmmHeading`, `cmmText`, biểu tượng PrimeIcons và màu theo biến theme.
 */
@Component({
  selector: 'dtnn-quality-report-notice-dialog',
  standalone: true,
  imports: [TranslatePipe, CmmButtonComponent, CmmHeadingDirective, CmmTextDirective],
  templateUrl: './notice-dialog.component.html',
  styleUrl: './notice-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class NoticeDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly host = inject(ElementRef<HTMLElement>);
  private readonly closeButton = viewChild('closeButton', { read: ElementRef });

  /** Nội dung cần báo. */
  readonly message = (inject(DynamicDialogConfig).data as NoticeDialogData | undefined)?.message ?? '';

  constructor() {
    // Mở popup thì đưa focus vào nút Đóng để Enter / Space đóng được ngay bằng bàn phím.
    afterNextRender(() => {
      const button = (this.closeButton()?.nativeElement as HTMLElement | undefined)?.querySelector('button');
      (button ?? this.host.nativeElement).focus();
    });
  }

  /** Nút Đóng / ✕: đóng popup. */
  handleClose(): void {
    this.dialogRef.close();
  }
}
