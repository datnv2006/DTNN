import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import {
  CdtnnFileUploadComponent,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmMessageComponent,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { finalize } from 'rxjs';
import { InspectionOrgImportResultDto } from '../../dto/inspection-org.dto';
import { InspectionOrgService } from '../../services/inspection-org.service';

const TEMPLATE_FILE_NAME = 'dm-to-chuc-danh-gia-su-phu-hop_mau.xlsx';
const XLSX_MIME = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';

/** Dialog Nhập từ file: chọn Excel → xác nhận → backend upsert theo MST và trả file log kết quả (Base64). */
@Component({
  selector: 'cdtnn-inspection-org-import-dialog',
  standalone: true,
  imports: [
    CommonModule,
    TranslatePipe,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmMessageComponent,
    CdtnnFileUploadComponent,
  ],
  templateUrl: './inspection-org-import-dialog.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class InspectionOrgImportDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly service = inject(InspectionOrgService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);

  /** Dung lượng tối đa của file nhập (MB) — quy tắc chung của BA, in ngay trong vùng tải. */
  readonly maxSizeMb = 20;

  readonly files = signal<File[]>([]);
  readonly selectedFile = computed(() => this.files()[0] ?? null);
  readonly uploading = signal(false);
  readonly downloadingTemplate = signal(false);
  readonly errorMessage = signal<string | null>(null);

  /** Sai định dạng / quá dung lượng do `cdtnn-file-upload` tự chặn và báo ngay dưới vùng tải. */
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
        next: (blob) => saveAs(blob, TEMPLATE_FILE_NAME),
        error: () => this.errorMessage.set(this.translate.instant('inspectionOrg.import.downloadTemplateFailed')),
      });
  }

  handleImport(): void {
    const file = this.selectedFile();
    if (!file) {
      this.errorMessage.set(this.translate.instant('inspectionOrg.import.fileRequired'));
      return;
    }
    if (this.uploading()) {
      return;
    }

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('inspectionOrg.import.confirmTitle'),
        description: this.translate.instant('inspectionOrg.import.confirmDesc', { fileName: file.name }),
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
        next: (res) => {
          const data = ((res as { data?: InspectionOrgImportResultDto })?.data ?? res) as InspectionOrgImportResultDto;
          this.downloadLog(data);

          // Mọi dòng đều lỗi: ở lại dialog để người dùng sửa file rồi nhập lại (file log đã được tải về).
          if (data?.totalRows > 0 && data?.successCount === 0) {
            this.errorMessage.set(
              this.translate.instant('inspectionOrg.import.failedAll', { errorCount: data.errorCount }),
            );
            return;
          }
          this.dialogRef.close(data);
        },
        error: (err) => this.errorMessage.set(this.extractErrorMessage(err)),
      });
  }

  /** Tự tải file Excel log kết quả (file gốc + cột Trạng thái / Chi tiết lỗi) sau khi nhập xong. */
  private downloadLog(data: InspectionOrgImportResultDto | undefined): void {
    if (!data?.fileContent) {
      return;
    }
    try {
      const bytes = Uint8Array.from(atob(data.fileContent), (c) => c.codePointAt(0) ?? 0);
      saveAs(new Blob([bytes], { type: XLSX_MIME }), data.fileName || 'log_import_to_chuc_danh_gia_su_phu_hop.xlsx');
    } catch (e) {
      console.error('Không lưu được file log import', e);
    }
  }

  /** Lấy câu lỗi dễ hiểu nhất từ body lỗi chuẩn liên danh `{ title, detail, message, data }`. */
  private extractErrorMessage(err: unknown): string {
    const { error: body, message } = (err ?? {}) as {
      error?: { detail?: unknown; message?: unknown; title?: unknown; data?: unknown } | string;
      message?: string;
    };
    if (typeof body === 'string' && body) {
      return body;
    }
    if (body && typeof body === 'object') {
      const candidates: [unknown, string[]][] = [
        [body.detail, []],
        [body.message, ['Error occurred', 'Validation failed']],
        [body.title, ['Error occurred']],
        [body.data, []],
      ];
      for (const [value, ignored] of candidates) {
        if (typeof value === 'string' && value && !ignored.includes(value)) {
          return value;
        }
      }
    }
    return message || this.translate.instant('inspectionOrg.import.failed');
  }

  handleCancel(): void {
    this.dialogRef.close(false);
  }
}
