import { CommonModule } from '@angular/common';
import { HttpResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import {
  CdtnnFileUploadComponent,
  CmmButtonComponent,
  CmmHeadingDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { saveBlobResponse } from '../../../../report-config/shared/services/file-download.util';
import { GoodsAttributeService } from '../../services/goods-attribute.service';

export interface ImportSummary {
  totalRows: number;
  successCount: number;
  errorCount: number;
  errorDetails: string[];
}

@Component({
  selector: 'cdtnn-goods-attribute-import-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmHeadingDirective, CmmButtonComponent, CdtnnFileUploadComponent],
  templateUrl: './goods-attribute-import-dialog.component.html',
  styleUrl: './goods-attribute-import-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsAttributeImportDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);
  private readonly service = inject(GoodsAttributeService);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);

  /** Dung lượng tối đa của file nhập (MB) — quy tắc chung của BA, in ra ngay trong vùng tải. */
  readonly maxSizeMb = 20;

  readonly files = signal<File[]>([]);
  readonly selectedFile = computed(() => this.files()[0] ?? null);
  readonly errorMessage = signal<string | null>(null);
  readonly importing = signal(false);
  readonly importSummary = signal<ImportSummary | null>(null);
  readonly hasSuccess = signal(false);

  /** Định dạng / dung lượng sai do `cdtnn-file-upload` tự chặn và báo ngay dưới vùng tải. */
  onFilesChange(files: File[]): void {
    this.files.set(files);
    this.errorMessage.set(null);
  }

  clearFile(): void {
    this.files.set([]);
    this.errorMessage.set(null);
    this.importSummary.set(null);
  }

  downloadTemplate(): void {
    this.service.downloadTemplate().subscribe({
      next: (blob: Blob) => {
        const url = window.URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'Mau_nhap_thuoc_tinh_hang_hoa.xlsx';
        link.click();
        window.URL.revokeObjectURL(url);
        this.toastService.success(this.translate.instant('goodsAttribute.message.downloadTemplateSuccess'));
      },
      error: () => {
        this.toastService.error(this.translate.instant('goodsAttribute.message.downloadTemplateError'));
      },
    });
  }

  handleImport(): void {
    const file = this.selectedFile();
    if (!file || this.importing()) {
      return;
    }

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('goodsAttribute.import.confirmTitle'),
        description: this.translate.instant('goodsAttribute.import.confirmDesc', { fileName: file.name }),
        iconType: DIALOG_ICON_ENUM.INFO,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (confirmRef: DynamicDialogRef) => {
          confirmRef.close(true);
          this.executeImport(file);
        },
        closeHandler: (confirmRef: DynamicDialogRef) => confirmRef.close(false),
      })
      .subscribe();
  }

  private executeImport(file: File): void {
    this.importing.set(true);
    this.errorMessage.set(null);

    this.service.importExcel(file).subscribe({
      next: (response: HttpResponse<Blob>) => {
        this.importing.set(false);

        // 1. Tự động tải file log kết quả về máy người dùng và giải phóng RAM (revokeObjectURL)
        saveBlobResponse(response, 'log_import_thuoc_tinh_hang_hoa.xlsx');

        // 2. Đọc thống kê và chi tiết lỗi từ custom headers của response
        const totalRows = Number(response.headers.get('x-total-rows') || 0);
        const successCount = Number(response.headers.get('x-success-count') || 0);
        const errorCount = Number(response.headers.get('x-error-count') || 0);
        const rawMsg = response.headers.get('x-status-message');
        const statusMsg = rawMsg ? decodeURIComponent(rawMsg.replaceAll('+', ' ')) : null;
        const rawDetails = response.headers.get('x-error-details');
        const errorDetails = rawDetails ? decodeURIComponent(rawDetails.replaceAll('+', ' ')).split('|||') : [];

        if (successCount > 0) {
          this.hasSuccess.set(true);
        }

        // 3. Xử lý kịch bản theo đúng đặc tả tài liệu:
        if (errorCount === 0) {
          // Khi 100% bản ghi thành công (theo AC11): Đóng popup và hiển thị thông báo thành công
          this.toastService.success(
            statusMsg || this.translate.instant('goodsAttribute.message.importSuccessCount', { count: successCount }),
          );
          this.dialogRef.close(true);
        } else {
          // Khi có bản ghi lỗi: Giữ popup mở, hiển thị bảng tổng kết số lượng, chi tiết lỗi và hướng dẫn kiểm tra file log.
          // Không bật toast popup ngoài màn hình để tránh trùng lặp và gây khó chịu cho người dùng.
          this.importSummary.set({
            totalRows,
            successCount,
            errorCount,
            errorDetails,
          });
        }
      },
      error: async (err) => {
        this.importing.set(false);
        let errorMsg = this.translate.instant('goodsAttribute.message.importError');
        if (err?.error instanceof Blob) {
          try {
            const text = await err.error.text();
            const json = JSON.parse(text);
            errorMsg = json.detail ?? json.title ?? json.message ?? errorMsg;
          } catch {
            // fallback
          }
        } else if (err?.error) {
          errorMsg = err.error.detail ?? err.error.title ?? err.error.message ?? errorMsg;
        }
        this.errorMessage.set(errorMsg);
      },
    });
  }

  handleCancel(): void {
    this.dialogRef.close(this.hasSuccess());
  }
}
