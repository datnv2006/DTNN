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
import {
  MINISTRY_OPENING_STOCK_IMPORT_MAX_SIZE_MB,
  MINISTRY_OPENING_STOCK_TEMPLATE_FILE_NAME,
} from '../../constants/ministry-opening-stock.const';
import type { OpeningStockImportResult } from '../../dto/ministry-opening-stock.dto';
import { MinistryOpeningStockService } from '../../services/ministry-opening-stock.service';

const XLSX_MIME = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';
const XLS_MIME = 'application/vnd.ms-excel';

/** Popup **Nhập từ file** Tồn kho ban đầu Bộ/Ngành (.xlsx/.xls, khớp theo Mã; dòng lỗi bỏ qua). */
@Component({
  selector: 'dtnn-ministry-opening-stock-import-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CdtnnFileUploadComponent],
  templateUrl: './ministry-opening-stock-import-dialog.component.html',
  styleUrl: './ministry-opening-stock-import-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MinistryOpeningStockImportDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly service = inject(MinistryOpeningStockService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);

  /** Dung lượng tối đa (MB) in ngay trong vùng tải — quy tắc chung của BA. */
  readonly maxSizeMb = MINISTRY_OPENING_STOCK_IMPORT_MAX_SIZE_MB;

  readonly files = signal<File[]>([]);
  readonly selectedFile = computed(() => this.files()[0] ?? null);
  readonly uploading = signal(false);
  readonly downloadingTemplate = signal(false);
  readonly errorMessage = signal<string | null>(null);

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
        next: (blob) => saveAs(blob, MINISTRY_OPENING_STOCK_TEMPLATE_FILE_NAME),
        error: () =>
          this.errorMessage.set(this.translate.instant('ministryOpeningStock.import.downloadTemplateFailed')),
      });
  }

  handleImport(): void {
    const file = this.selectedFile();
    if (!file) {
      this.errorMessage.set(this.translate.instant('ministryOpeningStock.import.fileRequired'));
      return;
    }
    if (this.uploading()) {
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('ministryOpeningStock.import.confirmTitle'),
        description: this.translate.instant('ministryOpeningStock.import.confirmDesc', { fileName: file.name }),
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

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  private executeImport(file: File): void {
    this.uploading.set(true);
    this.errorMessage.set(null);
    this.service
      .importFile(file)
      .pipe(finalize(() => this.uploading.set(false)))
      .subscribe({
        // Lỗi HTTP (file sai định dạng, thiếu cột, quá 5000 dòng…) do interceptor toàn cục hiện toast.
        next: (result) => {
          this.downloadResultFile(result);
          if (result.total > 0 && result.imported === 0) {
            // Không dòng nào nhập được: giữ popup mở để người dùng sửa file kết quả vừa tải về rồi nhập lại.
            this.errorMessage.set(
              result.message ||
                this.translate.instant('ministryOpeningStock.import.failedAll', { count: result.skipped }),
            );
            return;
          }
          this.dialogRef.close(result);
        },
      });
  }

  /** Có dòng lỗi thì BE trả file gốc + cột "Ghi chú lỗi" (base64) — tự tải về cho người dùng sửa. */
  private downloadResultFile(result: OpeningStockImportResult): void {
    if (!result.resultFileBase64) {
      return;
    }
    try {
      const bytes = Uint8Array.from(atob(result.resultFileBase64), (char) => char.codePointAt(0) ?? 0);
      const fileName = result.resultFileName || 'ket-qua-nhap_bn-ton-kho.xlsx';
      saveAs(new Blob([bytes], { type: fileName.endsWith('.xls') ? XLS_MIME : XLSX_MIME }), fileName);
    } catch {
      this.errorMessage.set(this.translate.instant('ministryOpeningStock.import.resultFileFailed'));
    }
  }
}
