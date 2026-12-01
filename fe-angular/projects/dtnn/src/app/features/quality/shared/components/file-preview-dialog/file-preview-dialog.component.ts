import { ChangeDetectionStrategy, Component, DestroyRef, type OnDestroy, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DomSanitizer, type SafeResourceUrl } from '@angular/platform-browser';
import { CmmButtonComponent, CmmHeadingDirective } from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { QualityFileDownloadService } from '../../services/quality-file-download.service';
import { fileExtension, previewKindOf, previewMimeOf } from '../../utils/quality-file-preview.util';

/** Dữ liệu popup "Xem tài liệu": một dòng của bảng tài liệu đính kèm. */
export interface QualityFilePreviewData {
  /** Tên tài liệu (ô nhập tay của dòng) — rỗng nếu chưa nhập. */
  documentName?: string | null;
  /** Tên tệp — rỗng nếu dòng chưa có tệp. */
  fileName?: string | null;
  /** Id tệp trên kho; `null` = dòng chưa có tệp thật. */
  fileId?: number | null;
}

/**
 * Nội dung popup đang hiện:
 * - `empty` dòng trống · `info` có tên nhưng chưa có tệp (hiện thông tin dòng);
 * - `loading` / `failed` đang tải / tải lỗi nội dung tệp;
 * - `pdf` / `image` xem trực tiếp · `other` định dạng khác (thông tin tệp + Tải xuống).
 */
export type QualityFilePreviewState = 'empty' | 'info' | 'loading' | 'failed' | 'pdf' | 'image' | 'other';

/**
 * Popup **Xem tài liệu — <tên tệp / tên tài liệu>** của bảng tài liệu đính kèm (md Quản lý chứng thư dòng 118, 135; prototype
 * `shared/qlcl-file-preview.js`). Ba ca theo dòng:
 * 1. dòng có tệp thật (vừa tải lên hoặc đã lưu) — PDF / ảnh xem ngay trong popup kèm Tải xuống; định dạng khác hiện thông tin
 *    tệp kèm Tải xuống;
 * 2. dòng có tên nhưng chưa có tệp — hiện thông tin dòng;
 * 3. dòng trống — "Dòng này chưa có tài liệu để xem.".
 *
 * Nội dung tệp tải qua `QualityFileDownloadService.getBlob` (có token) rồi hiện bằng blob URL của chính popup; popup đóng thì
 * thu hồi URL và hủy lượt tải còn dở.
 */
@Component({
  selector: 'dtnn-quality-file-preview-dialog',
  standalone: true,
  imports: [TranslatePipe, CmmButtonComponent, CmmHeadingDirective],
  templateUrl: './file-preview-dialog.component.html',
  styleUrl: './file-preview-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class QualityFilePreviewDialogComponent implements OnDestroy {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly files = inject(QualityFileDownloadService);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as QualityFilePreviewData;

  readonly documentName = (this.data.documentName ?? '').trim();
  readonly fileName = (this.data.fileName ?? '').trim();
  private readonly fileId = this.data.fileId ?? null;
  readonly extension = fileExtension(this.fileName);
  /** Tiêu đề "Xem tài liệu — <tên tệp / tên tài liệu>"; dòng trống thì dùng tên mặc định. */
  readonly title = this.fileName || this.documentName || this.translate.instant('qualityFilePreview.defaultName');

  readonly state = signal<QualityFilePreviewState>(this.initialState());
  /** Nguồn khung PDF / thẻ ảnh — chỉ có khi `state` là `pdf` / `image`. */
  readonly pdfUrl = signal<SafeResourceUrl | null>(null);
  readonly imageUrl = signal<string | null>(null);
  readonly sizeKb = signal(0);
  /** Có nội dung tệp để tải về (đã tải xong). */
  readonly canDownload = computed(() => ['pdf', 'image', 'other'].includes(this.state()));

  /** Blob URL của nội dung đã tải — dùng cho khung xem lẫn nút Tải xuống; thu hồi khi đóng popup. */
  private objectUrl: string | null = null;

  constructor() {
    if (this.fileId != null) {
      this.load(this.fileId);
    }
  }

  private initialState(): QualityFilePreviewState {
    if (this.fileId != null) {
      return 'loading';
    }
    return this.fileName || this.documentName ? 'info' : 'empty';
  }

  private load(fileId: number): void {
    this.files
      .getBlob(fileId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (blob) => this.showContent(blob),
        error: () => this.state.set('failed'),
      });
  }

  private showContent(blob: Blob): void {
    const mime = previewMimeOf(this.fileName);
    const content = mime ? new Blob([blob], { type: mime }) : blob;
    this.objectUrl = URL.createObjectURL(content);
    this.sizeKb.set(Math.max(1, Math.round(blob.size / 1024)));
    const kind = previewKindOf(this.fileName);
    if (kind === 'pdf') {
      // Blob URL do chính popup tạo ra từ nội dung tải về — không phải chuỗi người dùng nhập nên an toàn để bỏ kiểm tra.
      this.pdfUrl.set(this.sanitizer.bypassSecurityTrustResourceUrl(this.objectUrl)); // NOSONAR typescript:S6268 — blob: URL tự tạo từ URL.createObjectURL
    } else if (kind === 'image') {
      this.imageUrl.set(this.objectUrl);
    }
    this.state.set(kind);
  }

  /** Lưu nội dung đã tải về máy với đúng tên tệp. */
  download(): void {
    if (!this.objectUrl) {
      return;
    }
    const link = document.createElement('a');
    link.href = this.objectUrl;
    link.download = this.fileName || (this.fileId != null ? `file-${this.fileId}` : 'file');
    link.click();
  }

  /** Nút Đóng / dấu × / bấm ra ngoài popup (core gọi đúng tên `handleCancel`). */
  handleCancel(): void {
    this.dialogRef.close();
  }

  ngOnDestroy(): void {
    if (this.objectUrl) {
      URL.revokeObjectURL(this.objectUrl);
    }
  }
}
