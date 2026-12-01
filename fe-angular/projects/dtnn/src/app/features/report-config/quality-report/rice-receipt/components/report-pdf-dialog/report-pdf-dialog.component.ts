import { ChangeDetectionStrategy, Component, computed, ElementRef, inject, input, output, viewChild } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { CmmButtonComponent } from '@cdtnn-core/ui';
import { HasPermissionDirective } from '@core/directives/has-permission.directive';
import { TranslatePipe } from '@ngx-translate/core';
import { DialogModule } from 'primeng/dialog';
import { ViewerState } from '../../dto/rice-receipt.dto';

/**
 * Khung xem biểu mẫu PDF của màn Báo cáo chất lượng gạo nhập kho.
 *
 * Theo demo: cố định giữa màn hình, tiêu đề là mã báo cáo, các nút cùng hàng tiêu đề, không có thanh công cụ PDF.
 *
 * Một khung, ba chế độ theo `viewer.mode`:
 *  - `preview` (Xem báo cáo) và `detail` (bản đã lưu): nút In · Xuất PDF · Xuất Excel; bản đã lưu có thêm Gửi duyệt /
 *    Phê duyệt / Từ chối / Hủy theo cờ quyền của dòng;
 *  - `create` (màn hình lập): nút Lưu · Xuất excel.
 *
 * Component chỉ hiển thị và phát sự kiện; gọi API nằm ở `RiceReceiptFacade`. Theo mẫu `p-dialog` +
 * `<iframe>` của màn Xem/Xuất báo cáo (`report-viewer`).
 */
@Component({
  selector: 'cdtnn-quality-report-pdf-dialog',
  standalone: true,
  imports: [TranslatePipe, CmmButtonComponent, DialogModule, HasPermissionDirective],
  templateUrl: './report-pdf-dialog.component.html',
  styleUrl: './report-pdf-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportPdfDialogComponent {
  private readonly sanitizer = inject(DomSanitizer);

  /** Khung đang mở; `null` = đóng. */
  readonly viewer = input<ViewerState | null>(null);
  /** Tên báo cáo đã dịch — ghép vào tiêu đề "Xem biểu mẫu …" / "Lập biểu mẫu …". */
  readonly reportName = input.required<string>();
  /** Mã chức năng của báo cáo: không có quyền thì ẩn cả hàng nút. */
  readonly permission = input.required<string>();
  /** Đang gọi API — khóa nút để không bấm hai lần. */
  readonly busy = input(false);

  readonly closed = output<void>();
  readonly save = output<void>();
  readonly submitReport = output<void>();
  readonly approveReport = output<void>();
  /** Nút Từ chối (bản Chờ duyệt, đúng bước của người dùng). */
  readonly rejectReport = output<void>();
  /** Nút Hủy (bản Đã duyệt, người trong luồng phê duyệt của đơn vị cấp trên). */
  readonly cancelReport = output<void>();
  readonly saveSubmit = output<void>();
  readonly exportPdf = output<void>();
  readonly exportExcel = output<void>();

  private readonly frame = viewChild<ElementRef<HTMLIFrameElement>>('frame');

  /** Mã hiện ở tiêu đề (như demo): Mã báo cáo của bản đã lưu, hoặc mã dự kiến khi lập; Xem báo cáo chưa có mã thì null. */
  readonly titleCode = computed(() => this.viewer()?.row?.reportCode ?? this.viewer()?.reportCode ?? null);

  readonly titleKey = computed(() =>
    this.viewer()?.mode === 'create' ? 'qualityReport.viewer.createTitle' : 'qualityReport.viewer.viewTitle',
  );

  /**
   * Địa chỉ cho `<iframe>`. Chỉ nhận blob URL cùng origin do chính app tạo; mọi URL khác (http,
   * `javascript:`, `data:`, blob của origin lạ) bị bỏ — cùng cách kiểm tra với `report-viewer`.
   */
  readonly src = computed<SafeResourceUrl | null>(() => {
    const url = this.viewer()?.url;
    if (!url?.startsWith(`blob:${globalThis.location.origin}/`)) {
      return null;
    }
    // Chỉ tới đây khi url là blob: cùng origin do app tự tạo — xem điều kiện ngay trên. `#toolbar=0&navpanes=0`
    // ẩn thanh công cụ (Draw, xoay, lưu…) của trình xem PDF có sẵn trong trình duyệt, như demo; In / Xuất ở hàng tiêu đề.
    return this.sanitizer.bypassSecurityTrustResourceUrl(`${url}#toolbar=0&navpanes=0`); // NOSONAR
  });

  /** Người dùng đóng khung (nút X, phím Esc). */
  handleVisibleChange(visible: boolean): void {
    if (!visible) {
      this.closed.emit();
    }
  }

  /** Nút In: mở hộp thoại in của trình duyệt cho file đang xem; trình duyệt chặn thì mở PDF ở tab mới. */
  handlePrint(): void {
    try {
      const frameWindow = this.frame()?.nativeElement.contentWindow;
      if (!frameWindow) {
        throw new Error('no frame');
      }
      frameWindow.focus();
      frameWindow.print();
    } catch {
      const url = this.viewer()?.url;
      if (url) {
        globalThis.open(url, '_blank', 'noopener');
      }
    }
  }
}
