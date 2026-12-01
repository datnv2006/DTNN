import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, type ElementRef, ViewChild, inject, signal } from '@angular/core';
import { CmmButtonComponent } from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { type Observable, finalize } from 'rxjs';
import type { QualityCriteriaImportResult } from '../../dto/quality-criteria.dto';

/** Số lý do bỏ qua hiện trong khung lỗi — nhiều hơn thì cuộn trong khung, không cắt bớt. */
const MAX_ERRORS_SHOWN = 20;

/**
 * Dữ liệu facade truyền vào popup nhập file.
 *
 * ⚠️ Popup mở qua PrimeNG `DialogService` nên nhận injector GỐC — KHÔNG `inject()` được
 * `QualityCriteriaService` khai ở route. Vì vậy facade đưa 2 hàm gọi API vào đây thay vì để dialog
 * tự gọi service (cùng bài học với popup dòng chỉ tiêu ngày 2026-09-14).
 */
export interface QualityCriteriaImportDialogData {
  /** Tải file .xlsx mẫu. */
  downloadTemplate: () => Observable<Blob>;
  /** Gửi file lên backend; kết quả có số dòng ghi được + lý do bỏ qua từng dòng. */
  importFile: (file: File) => Observable<QualityCriteriaImportResult>;
  /** Tên file mẫu khi lưu về máy. */
  templateFileName: string;
}

/**
 * Popup **Nhập dữ liệu từ file** của màn Chỉ tiêu chất lượng / Chỉ tiêu kho — bám popup
 * `openImportModal` của prototype và cùng bố cục với popup nhập của các màn danh mục
 * (`goods-category-import-dialog`): tiêu đề + link Tải file mẫu, vùng kéo-thả / Chọn file, chip
 * file đã chọn, khung lỗi inline, nút Hủy / Nhập dữ liệu.
 *
 * Nhận `.xlsx` / `.xls` / `.csv` (md 12/10 và 21/10): backend đọc Excel bằng Apache POI, CSV dựng thành sheet rồi đi
 * chung đường kiểm cột (`QualityCriteriaExcelHelper.csvToWorkbook`).
 *
 * Đóng popup với kết quả nhập khi có ít nhất một dòng ghi được (facade hiện toast + nạp lại bảng);
 * không dòng nào vào thì GIỮ popup và hiện lý do từng dòng để người dùng sửa file rồi thử lại.
 */
@Component({
  selector: 'dtnn-criteria-import-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent],
  templateUrl: './criteria-import-dialog.component.html',
  styleUrl: './criteria-import-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CriteriaImportDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly translate = inject(TranslateService);

  private readonly data = this.dialogConfig.data as QualityCriteriaImportDialogData;

  @ViewChild('fileInput') fileInputRef?: ElementRef<HTMLInputElement>;

  readonly selectedFile = signal<File | null>(null);
  readonly isDragOver = signal(false);
  readonly uploading = signal(false);
  readonly downloadingTemplate = signal(false);
  readonly errorMessage = signal<string | null>(null);
  /** Lý do bỏ qua từng dòng do backend trả về — hiện nguyên văn, không rút gọn. */
  readonly rowErrors = signal<string[]>([]);

  get formattedFileSize(): string {
    const file = this.selectedFile();
    if (!file) {
      return '';
    }
    const bytes = file.size;
    if (bytes < 1024) {
      return `${bytes} B`;
    }
    if (bytes < 1024 * 1024) {
      return `${(bytes / 1024).toFixed(1)} KB`;
    }
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  }

  onDragOver(event: DragEvent): void {
    event.preventDefault();
    event.stopPropagation();
    this.isDragOver.set(true);
  }

  onDragLeave(event: DragEvent): void {
    event.preventDefault();
    event.stopPropagation();
    this.isDragOver.set(false);
  }

  onDrop(event: DragEvent): void {
    event.preventDefault();
    event.stopPropagation();
    this.isDragOver.set(false);
    const file = event.dataTransfer?.files?.[0];
    if (file) {
      this.handleFile(file);
    }
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file) {
      this.handleFile(file);
    }
    // Xóa giá trị để chọn LẠI ĐÚNG tệp vừa rồi vẫn bắn `change` (trình duyệt bỏ qua nếu trùng).
    input.value = '';
  }

  handleFile(file: File): void {
    this.clearErrors();
    const lowerName = file.name.toLowerCase();
    if (!['.xlsx', '.xls', '.csv'].some((ext) => lowerName.endsWith(ext))) {
      this.errorMessage.set(this.translate.instant('qualityCriteria.import.unsupportedFormat'));
      this.selectedFile.set(null);
      return;
    }
    // Chụp NỘI DUNG file ngay lúc chọn. Chrome gửi upload theo đường dẫn và kiểm lại mtime lúc gửi:
    // người dùng mở file trong Excel lưu thêm một lần giữa "Chọn file" và "Nhập dữ liệu" là request
    // chết với net::ERR_UPLOAD_FILE_CHANGED — Angular chỉ báo "0 Unknown Error", không có gợi ý gì.
    // Đọc vào bộ nhớ thì gửi đúng bản đã chọn, không còn phụ thuộc file trên đĩa.
    file.arrayBuffer().then(
      (buffer) =>
        this.selectedFile.set(new File([buffer], file.name, { type: file.type, lastModified: file.lastModified })),
      () => {
        this.selectedFile.set(null);
        this.errorMessage.set(this.translate.instant('qualityCriteria.import.readFailed'));
      },
    );
  }

  removeFile(event?: Event): void {
    event?.stopPropagation();
    this.selectedFile.set(null);
    this.clearErrors();
  }

  handleDownloadTemplate(): void {
    if (this.downloadingTemplate()) {
      return;
    }
    this.downloadingTemplate.set(true);
    this.data
      .downloadTemplate()
      .pipe(finalize(() => this.downloadingTemplate.set(false)))
      .subscribe({
        next: (blob) => saveAs(blob, this.data.templateFileName),
        error: () => this.errorMessage.set(this.translate.instant('qualityCriteria.import.downloadTemplateFailed')),
      });
  }

  handleImport(): void {
    const file = this.selectedFile();
    if (!file) {
      this.errorMessage.set(this.translate.instant('qualityCriteria.import.fileRequired'));
      return;
    }
    if (this.uploading()) {
      return;
    }
    this.uploading.set(true);
    this.clearErrors();
    this.data
      .importFile(file)
      .pipe(finalize(() => this.uploading.set(false)))
      .subscribe({
        next: (result) => {
          if (result.imported > 0) {
            this.dialogRef.close(result);
            return;
          }
          // Không dòng nào vào: giữ popup, hiện lý do để người dùng sửa file — báo "xong" ở đây là
          // cách chắc chắn nhất để họ không biết dữ liệu chưa vào.
          this.errorMessage.set(this.translate.instant('qualityCriteria.import.noneImported'));
          this.rowErrors.set(result.errors.slice(0, MAX_ERRORS_SHOWN));
        },
        // AppInterceptor đã hiện toast lỗi từ backend; ở đây chỉ ghi thêm vào khung lỗi của popup.
        // Mã 0 = trình duyệt không gửi được tới máy chủ (file đổi sau khi chọn, phần mềm chặn upload,
        // mất mạng) — backend chưa hề nhận request, nên gợi ý khác với lỗi backend trả về.
        error: (error: unknown) => {
          const status = (error as { status?: number } | null)?.status;
          this.errorMessage.set(
            this.translate.instant(
              status === 0 ? 'qualityCriteria.import.networkError' : 'qualityCriteria.import.failed',
            ),
          );
        },
      });
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  private clearErrors(): void {
    this.errorMessage.set(null);
    this.rowErrors.set([]);
  }
}
