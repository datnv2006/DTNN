import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import {
  CdtnnFileUploadComponent,
  CmmButtonComponent,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { finalize } from 'rxjs';
import { GoodsCategoryService } from '../../services/goods-category.service';

@Component({
  selector: 'cdtnn-goods-category-import-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CdtnnFileUploadComponent],
  templateUrl: './goods-category-import-dialog.component.html',
  styleUrl: './goods-category-import-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsCategoryImportDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly service = inject(GoodsCategoryService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);

  /** Dung lượng tối đa của file nhập (MB) — quy tắc chung của BA, in ra ngay trong vùng tải. */
  readonly maxSizeMb = 20;

  readonly files = signal<File[]>([]);
  readonly selectedFile = computed(() => this.files()[0] ?? null);
  readonly uploading = signal(false);
  readonly downloadingTemplate = signal(false);
  readonly errorMessage = signal<string | null>(null);

  /** Định dạng / dung lượng sai do `cdtnn-file-upload` tự chặn và báo ngay dưới vùng tải. */
  onFilesChange(files: File[]): void {
    this.files.set(files);
    this.errorMessage.set(null);
  }

  handleDownloadTemplate(): void {
    if (this.downloadingTemplate()) {
      return;
    }
    this.downloadingTemplate.set(true);
    this.service
      .downloadTemplate()
      .pipe(finalize(() => this.downloadingTemplate.set(false)))
      .subscribe({
        next: (blob) => {
          saveAs(blob, 'dm-loai-hang-hoa_mau.xlsx');
        },
        error: () => {
          this.errorMessage.set(
            this.translate.instant('goodsCategory.import.downloadTemplateFailed') ||
              'Không thể tải file mẫu. Vui lòng thử lại sau.',
          );
        },
      });
  }

  handleImport(): void {
    const file = this.selectedFile();
    if (!file) {
      this.errorMessage.set(
        this.translate.instant('goodsCategory.import.fileRequired') || 'Vui lòng chọn file cần nhập dữ liệu.',
      );
      return;
    }
    if (this.uploading()) {
      return;
    }

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('goodsCategory.import.confirmTitle'),
        description: this.translate.instant('goodsCategory.import.confirmDesc', { fileName: file.name }),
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
    this.uploading.set(true);
    this.errorMessage.set(null);

    this.service
      .importExcel(file)
      .pipe(finalize(() => this.uploading.set(false)))
      .subscribe({
        next: (res: any) => {
          const data = res?.data || res;
          // Chỉ đạo của Leader: Tự động tải file Excel log kết quả cho người dùng sau khi import xong
          if (data?.fileContent) {
            try {
              const byteCharacters = atob(data.fileContent);
              const byteNumbers = new Array(byteCharacters.length);
              for (let i = 0; i < byteCharacters.length; i++) {
                byteNumbers[i] = byteCharacters.codePointAt(i);
              }
              const byteArray = new Uint8Array(byteNumbers);
              const blob = new Blob([byteArray], {
                type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
              });
              saveAs(blob, data.fileName || 'log_import_loai_hang_hoa.xlsx');
            } catch (e) {
              console.error('Error saving error log file', e);
            }
          }

          if (data?.totalRows > 0 && data?.successCount === 0) {
            this.errorMessage.set(
              this.translate.instant('goodsCategory.import.failedAll', { errorCount: data.errorCount }) ||
                `Tất cả ${data.errorCount} dòng đều bị lỗi. Đã tự động tải file log kết quả.`,
            );
            return;
          }

          this.dialogRef.close(data);
        },
        error: (err) => {
          const body = err?.error;
          let msg = this.translate.instant('goodsCategory.import.failed') || 'Nhập dữ liệu thất bại';
          if (typeof body?.detail === 'string' && body.detail) {
            msg = body.detail;
          } else if (
            typeof body?.message === 'string' &&
            body.message &&
            body.message !== 'Error occurred' &&
            body.message !== 'Validation failed'
          ) {
            msg = body.message;
          } else if (typeof body?.title === 'string' && body.title && body.title !== 'Error occurred') {
            msg = body.title;
          } else if (typeof body?.data === 'string' && body.data) {
            msg = body.data;
          } else if (typeof body === 'string' && body) {
            msg = body;
          } else if (err?.message) {
            msg = err.message;
          }
          this.errorMessage.set(msg);
        },
      });
  }

  handleCancel(): void {
    this.dialogRef.close(false);
  }
}
