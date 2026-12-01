import { ChangeDetectionStrategy, Component, DestroyRef, type ElementRef, inject, type OnDestroy, type OnInit, signal, ViewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CmmButtonComponent, DialogHeaderComponent } from '@cdtnn-core/ui';
import { SanitizeUrlPipe } from '@core/pipes/sanitize-url.pipe';
import { TranslatePipe } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { finalize, from, type Observable } from 'rxjs';
import type { DocPreviewContent, DocPreviewContentRequest } from '../../dto/document-dynamic.dto';
import { blobErrorMessage } from '../../utils/blob-error.util';
import { documentFileName } from '../../utils/document-file-name.util';

/** Dữ liệu truyền vào popup qua `CommonDialogService.openDialog(..., data)`. */
export interface DocumentPrintPreviewData {
  /** Nguồn văn bản PDF — popup tự đăng ký, hiện lỗi BE nếu thất bại. */
  source$: Observable<Blob>;
  /** Hiện Phê duyệt · Từ chối (chứng từ đang chờ duyệt). Bấm thì popup đóng và trả {@link DocumentPrintPreviewResult}. */
  canDecide?: boolean;
  /** Dòng chú thích phía trên văn bản. */
  banner?: string | null;
  /** Tiêu đề popup (khóa i18n hoặc câu nguyên văn); bỏ trống = "Xem văn bản" của bản dịch `documentPrint.title`. */
  title?: string;
  /** Dòng phụ dưới tiêu đề — vd md 08 QLCL: "Vai trò đăng nhập: <tên người đăng nhập>". */
  subtitle?: string | null;
  /** Dòng tiêu đề khối ngay trên văn bản — vd md 08: "XEM TRƯỚC BIÊN BẢN ĐỐI CHIẾU CÁC CHỈ TIÊU CHẤT LƯỢNG"; bỏ trống = không hiện. */
  sectionTitle?: string | null;
  loadContent?: () => Observable<DocPreviewContent>;
  saveContent?: (request: DocPreviewContentRequest) => Observable<DocPreviewContent>;
  onContentSaved?: (content: DocPreviewContent) => void;
  reloadSource?: () => Observable<Blob>;
}

/** Giá trị popup trả khi đóng bằng Phê duyệt / Từ chối; đóng thường trả `undefined`. */
export type DocumentPrintPreviewResult = 'approve' | 'reject';

/**
 * Popup **Xem văn bản** của chứng từ: nhúng PDF (blob URL) vào iframe. Nút theo tài liệu BA: **Phê duyệt · Từ chối**
 * (chỉ khi chờ duyệt) · **In** · **Đóng**. Phê duyệt / Từ chối chỉ báo kết quả về màn gọi — màn đó mới có quyền xử lý.
 *
 * ACTION_POLICY có thể cho phép sửa nội dung qua callback, sau đó tải lại PDF. PDF lấy qua `HttpClient` (có token) rồi mới tạo blob URL nên
 * không cần mở tab mới; blob URL được thu hồi khi đóng popup.
 */
@Component({
  selector: 'dtnn-document-print-preview-dialog',
  standalone: true,
  imports: [CmmButtonComponent, DialogHeaderComponent, SanitizeUrlPipe, TranslatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="doc-print-dialog">
      <div class="doc-print-dialog__header">
        <div class="doc-print-dialog__title">
          <cmm-dialog-header [meta]="headerMeta" />
          @if (data.subtitle) {
            <p class="doc-print-dialog__subtitle">{{ data.subtitle }}</p>
          }
        </div>
        <div class="doc-print-dialog__actions">
          @if (content()?.editable && data.saveContent) {
            <cmm-button type="button" icon="pi pi-pencil" [label]="editing() ? 'Xong' : 'Sửa'"
              [disabled]="savingContent()" (onClick)="toggleContentEditing()" />
          }
          @if (data.canDecide && !editing()) {
            <cmm-button type="button" icon="pi pi-check" [label]="'documentPrint.approve' | translate" (onClick)="handleDecision('approve')" />
            <cmm-button
              type="button"
              severity="danger"
              [outlined]="true"
              icon="pi pi-ban"
              [label]="'documentPrint.reject' | translate"
              (onClick)="handleDecision('reject')"
            />
          }
          <cmm-button
            type="button"
            severity="secondary"
            [outlined]="true"
            icon="pi pi-print"
            [label]="'documentPrint.print' | translate"
            [disabled]="!blobUrl() || !pdfViewerEnabled || editing() || loading() || failed()"
            (onClick)="handlePrint()"
          />
          <cmm-button type="button" severity="secondary" [label]="'documentPrint.close' | translate" [disabled]="savingContent()" (onClick)="handleClose()" />
        </div>
      </div>

      @if (data.banner) {
        <div class="doc-print-dialog__banner" role="note">
          <i class="pi pi-info-circle"></i>
          <span>{{ data.banner }}</span>
        </div>
      }

      @if (data.sectionTitle) {
        <div class="doc-print-dialog__section-title">{{ data.sectionTitle }}</div>
      }

      <div class="doc-print-dialog__body">
        @if (editing()) {
          <div class="doc-print-dialog__editor">
            @for (field of content()?.fields; track field.fieldKey) {
              <div [id]="'preview-label-' + field.fieldKey">{{ field.label }}</div>
              <div contenteditable="true" role="textbox" aria-multiline="true"
                [attr.aria-labelledby]="'preview-label-' + field.fieldKey" [attr.contenteditable]="!savingContent()"
                [innerHTML]="field.html" (input)="changeContent(field.fieldKey, $event)" class="doc-print-dialog__editable"></div>
            }
            @if (contentError()) { <p role="alert">{{ contentError() }}</p> }
          </div>
        } @else if (loading()) {
          <div class="doc-print-dialog__state">
            <i class="pi pi-spin pi-spinner"></i>
            <p>{{ 'documentPrint.loading' | translate }}</p>
          </div>
        } @else if (failed()) {
          <div class="doc-print-dialog__state doc-print-dialog__state--error">
            <i class="pi pi-exclamation-triangle"></i>
            <p class="doc-print-dialog__error-title">{{ 'documentPrint.errorTitle' | translate }}</p>
            <p>{{ error() || ('documentPrint.errorDefault' | translate) }}</p>
          </div>
        } @else if (blobUrl() && !pdfViewerEnabled) {
          <div class="doc-print-dialog__state">
            <i class="pi pi-file-pdf"></i>
            <p class="doc-print-dialog__error-title">{{ 'documentPrint.viewerDisabledTitle' | translate }}</p>
            <p>{{ 'documentPrint.viewerDisabledHint' | translate }}</p>
            <cmm-button type="button" icon="pi pi-download" [label]="'documentPrint.download' | translate" (onClick)="handleDownload()" />
          </div>
        } @else if (blobUrl()) {
          <iframe #pdfFrame class="doc-print-dialog__pdf" [src]="blobUrl() | sanitizeUrl" [title]="'documentPrint.title' | translate"></iframe>
        }
      </div>
    </div>
  `,
  styles: [
    `
      .doc-print-dialog {
        display: flex;
        flex-direction: column;
        gap: 0.75rem;
        padding: 1rem;

        &__header {
          display: flex;
          align-items: center;
          justify-content: space-between;
          gap: 0.5rem;
        }

        // Host của cmm-dialog-header mặc định inline: cho nó chiếm phần còn lại để các nút nằm sát mép phải.
        &__title {
          display: block;
          flex: 1;
          min-width: 0;
        }

        &__subtitle {
          margin: 0.25rem 0 0;
          font-size: 0.875rem;
          color: var(--p-text-muted-color, #6b7280);
        }

        &__actions {
          display: flex;
          align-items: center;
          gap: 0.5rem;
        }

        &__section-title {
          font-weight: 700;
          text-align: center;
          text-transform: uppercase;
        }

        &__banner {
          display: flex;
          align-items: center;
          gap: 0.5rem;
          padding: 0.5rem 0.75rem;
          border-radius: var(--p-content-border-radius);
          background: var(--p-yellow-50, #fefce8);
          color: var(--p-yellow-800, #854d0e);
          font-size: 0.875rem;
        }

        &__body {
          height: 75vh;
          border: 1px solid var(--p-content-border-color);
          border-radius: var(--p-content-border-radius);
          background: var(--p-surface-100, #f3f4f6);
          overflow: hidden;
        }

        &__editor { height: 100%; overflow: auto; padding: 1.5rem; background: white; }
        &__editable { min-height: 22rem; padding: 1rem; border: 1px solid var(--p-content-border-color); margin: 0.5rem 0 1rem; }

        &__pdf {
          display: block;
          width: 100%;
          height: 100%;
          border: 0;
        }

        &__state {
          display: flex;
          flex-direction: column;
          align-items: center;
          justify-content: center;
          gap: 0.5rem;
          height: 100%;
          padding: 2rem;
          text-align: center;

          > i {
            font-size: 2rem;
          }

          p {
            margin: 0;
          }

          &--error > i {
            color: var(--p-red-500, #ef4444);
          }
        }

        &__error-title {
          font-weight: 600;
        }
      }
    `,
  ],
})
export class DocumentPrintPreviewDialogComponent implements OnInit, OnDestroy {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly destroyRef = inject(DestroyRef);
  readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as DocumentPrintPreviewData;

  @ViewChild('pdfFrame') pdfFrame?: ElementRef<HTMLIFrameElement>;

  /** Tiêu đề lấy từ `cmm-dialog-header` của core; nút × ẩn vì các nút thao tác đã nằm cùng hàng ở bên phải. */
  readonly headerMeta = {
    title: this.data.title || 'documentPrint.title',
    hideCloseIcon: true,
    closeHandler: () => this.handleClose(),
  };

  readonly loading = signal(true);
  /** Có lỗi (kể cả khi không đọc được message của BE). */
  readonly failed = signal(false);
  /** Message BE đọc được; null thì hiện câu mặc định. */
  readonly error = signal<string | null>(null);
  readonly blobUrl = signal<string | null>(null);
  /** false khi trình duyệt tắt trình xem PDF (Chrome "Tải tệp PDF xuống"): iframe chỉ hiện khung "Mở", In không ra văn bản. */
  readonly pdfViewerEnabled = (navigator as { pdfViewerEnabled?: boolean }).pdfViewerEnabled !== false;
  private blob: Blob | null = null;
  readonly content = signal<DocPreviewContent | null>(null);
  readonly editing = signal(false);
  readonly savingContent = signal(false);
  readonly contentError = signal<string | null>(null);
  private editedContents: Record<string, string> = {};

  ngOnInit(): void {
    this.loadPdf(this.data.source$);
    this.data.loadContent?.().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (content) => this.content.set(content),
      error: () => this.content.set(null),
    });
  }

  private loadPdf(source: Observable<Blob>): void {
    this.loading.set(true);
    this.failed.set(false);
    source.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (blob) => {
        this.revokeUrl();
        this.blob = blob;
        this.blobUrl.set(URL.createObjectURL(blob));
        this.loading.set(false);
      },
      error: (err: unknown) => {
        // Lỗi API trả tệp nằm trong Blob — đọc `message` của BE (vd "Loại chứng từ X chưa có mẫu in…").
        from(blobErrorMessage(err)).subscribe((message) => {
          this.error.set(message);
          this.failed.set(true);
          this.loading.set(false);
        });
      },
    });
  }

  changeContent(key: string, event: Event): void {
    this.editedContents[key] = (event.target as HTMLElement).innerHTML;
  }

  toggleContentEditing(): void {
    const current = this.content();
    if (!current?.editable || !this.data.saveContent || this.savingContent()) {
      return;
    }
    if (!this.editing()) {
      this.editedContents = Object.fromEntries(current.fields.map((field) => [field.fieldKey, field.html]));
      this.contentError.set(null);
      this.editing.set(true);
      return;
    }
    this.savingContent.set(true);
    this.data.saveContent({ revision: current.revision, contents: this.editedContents })
      .pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.savingContent.set(false))).subscribe({
        next: (saved) => {
          this.content.set(saved);
          this.data.onContentSaved?.(saved);
          this.editing.set(false);
          this.loadPdf(this.data.reloadSource?.() ?? this.data.source$);
        },
        error: (error: { error?: { detail?: string; message?: string } }) => {
          this.contentError.set(error.error?.detail || error.error?.message || 'Không lưu được nội dung. Vui lòng thử lại.');
        },
      });
  }

  ngOnDestroy(): void {
    this.revokeUrl();
  }

  handleClose(): void {
    if (this.savingContent()) {
      return;
    }
    this.dialogRef.close();
  }

  handlePrint(): void {
    this.pdfFrame?.nativeElement.contentWindow?.print();
  }

  handleDownload(): void {
    if (this.blob) {
      saveAs(this.blob, documentFileName('', this.blob.type));
    }
  }

  handleDecision(result: DocumentPrintPreviewResult): void {
    this.dialogRef.close(result);
  }

  private revokeUrl(): void {
    const url = this.blobUrl();
    if (url) {
      URL.revokeObjectURL(url);
    }
  }
}
