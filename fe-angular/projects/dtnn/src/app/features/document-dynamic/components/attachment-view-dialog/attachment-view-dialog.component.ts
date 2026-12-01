import { ChangeDetectionStrategy, Component, DestroyRef, inject, type OnDestroy, type OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CmmButtonComponent } from '@cdtnn-core/ui';
import { SanitizeUrlPipe } from '@core/pipes/sanitize-url.pipe';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { Observable } from 'rxjs';

/** Dữ liệu popup "Xem mẫu phiếu" (md 08 cột Đính kèm). */
export interface AttachmentViewData {
  fileName: string;
  /** Nội dung tệp đã tải lên — popup tự đăng ký, lỗi thì báo trong khung. */
  source$: Observable<Blob>;
}

const IMAGE_EXT = /\.(jpe?g|png)$/i;

/**
 * Popup **Xem mẫu phiếu — <tên file>**: ảnh hiện trực tiếp, PDF hiện trong khung xem; đóng bằng × hoặc bấm nền
 * (`dismissableMask` ở chỗ mở). Blob URL thu hồi khi đóng.
 */
@Component({
  selector: 'dtnn-attachment-view-dialog',
  standalone: true,
  imports: [CmmButtonComponent, SanitizeUrlPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-3">
      <div class="flex items-center justify-between gap-3">
        <h4 class="m-0 text-base font-bold break-all">Xem mẫu phiếu — {{ data.fileName }}</h4>
        <cmm-button type="button" [text]="true" icon="pi pi-times" ariaLabel="Đóng" (onClick)="close()" />
      </div>
      <div class="min-h-[320px] flex items-center justify-center bg-gray-50 rounded-lg">
        @if (loading()) {
          <i class="pi pi-spin pi-spinner text-2xl text-gray-400"></i>
        } @else if (failed()) {
          <p class="text-sm text-red-600">Không mở được tệp đính kèm.</p>
        } @else if (url()) {
          @if (isImage) {
            <img [src]="url()! | sanitizeUrl" [alt]="data.fileName" class="max-w-full max-h-[70vh] object-contain" />
          } @else {
            <iframe [src]="url()! | sanitizeUrl" [title]="data.fileName" class="w-full h-[70vh] border-0"></iframe>
          }
        }
      </div>
    </div>
  `,
})
export class AttachmentViewDialogComponent implements OnInit, OnDestroy {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly destroyRef = inject(DestroyRef);
  readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as AttachmentViewData;

  readonly isImage = IMAGE_EXT.test(this.data.fileName ?? '');
  readonly loading = signal(true);
  readonly failed = signal(false);
  readonly url = signal<string | null>(null);

  ngOnInit(): void {
    this.data.source$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (blob) => {
        // BE có thể trả application/octet-stream ⇒ đặt lại loại theo đuôi tệp để trình duyệt hiện được
        const type = this.isImage ? `image/${this.data.fileName.split('.').pop()}` : 'application/pdf';
        this.url.set(URL.createObjectURL(blob.type && blob.type !== 'application/octet-stream' ? blob : new Blob([blob], { type })));
        this.loading.set(false);
      },
      error: () => {
        this.failed.set(true);
        this.loading.set(false);
      },
    });
  }

  ngOnDestroy(): void {
    const url = this.url();
    if (url) {
      URL.revokeObjectURL(url);
    }
  }

  close(): void {
    this.dialogRef.close();
  }
}
