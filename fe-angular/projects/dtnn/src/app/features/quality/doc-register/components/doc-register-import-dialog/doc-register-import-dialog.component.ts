import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CdtnnFileUploadComponent, CmmButtonComponent } from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { finalize, from, switchMap } from 'rxjs';
import {
  DOC_REGISTER_IMPORT_ACCEPT,
  DOC_REGISTER_IMPORT_MAX_SIZE_MB,
  DOC_REGISTER_TEMPLATE_FILE_NAME,
} from '../../constants/doc-register.const';
import type { DocRegisterImportResult } from '../../dto/doc-register.dto';
import { DocRegisterService } from '../../services/doc-register.service';

/**
 * Popup **Nhập dữ liệu từ file** của màn Quản lý chứng thư (md "Màn hình Nhập từ file"): chọn / kéo thả `.xlsx`, `.xls`,
 * liên kết "Tải file mẫu" nằm ngay trong vùng tải; md chỉ có MỘT vùng chọn file (không kèm tệp đính kèm).
 *
 * Nhập xong mà không dòng nào lỗi: đóng popup, màn danh sách báo "Đã nhập N bản ghi." (md). Có dòng DB không nhận được
 * (backend báo "Dòng n: lý do") thì popup KHÔNG tự đóng mà hiện kết quả — số bản ghi đã nhập và lý do từng dòng lỗi — để
 * người dùng biết dòng nào phải sửa. File sai định dạng (thiếu cột bắt buộc / cột lạ) hiện đúng câu backend trong khung lỗi.
 *
 * Popup mở qua PrimeNG `DialogService` nên nhận injector GỐC; `DocRegisterService` là `providedIn: 'root'` nên inject được.
 */
@Component({
  selector: 'dtnn-doc-register-import-dialog',
  standalone: true,
  imports: [TranslatePipe, CmmButtonComponent, CdtnnFileUploadComponent],
  templateUrl: './doc-register-import-dialog.component.html',
  styleUrl: './doc-register-import-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocRegisterImportDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly service = inject(DocRegisterService);
  private readonly translate = inject(TranslateService);

  readonly accept = DOC_REGISTER_IMPORT_ACCEPT;
  readonly maxSizeMb = DOC_REGISTER_IMPORT_MAX_SIZE_MB;

  readonly files = signal<File[]>([]);
  readonly selectedFile = computed(() => this.files()[0] ?? null);
  readonly uploading = signal(false);
  readonly downloadingTemplate = signal(false);
  readonly errorMessage = signal<string | null>(null);
  /** Kết quả lần nhập vừa xong; có giá trị thì popup chuyển sang màn kết quả. */
  readonly result = signal<DocRegisterImportResult | null>(null);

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
        next: (blob) => saveAs(blob, DOC_REGISTER_TEMPLATE_FILE_NAME),
        error: () => this.errorMessage.set(this.translate.instant('qualityDocRegister.import.downloadTemplateFailed')),
      });
  }

  handleImport(): void {
    const file = this.selectedFile();
    if (!file) {
      this.errorMessage.set(this.translate.instant('qualityDocRegister.import.fileRequired'));
      return;
    }
    if (this.uploading()) {
      return;
    }
    this.uploading.set(true);
    this.errorMessage.set(null);
    // Chụp NỘI DUNG file ngay lúc gửi. Chrome gửi upload theo đường dẫn và kiểm lại mtime: người dùng lưu thêm file trong
    // Excel giữa "Chọn file" và "Nhập dữ liệu" là request chết với net::ERR_UPLOAD_FILE_CHANGED (Angular chỉ báo "0 Unknown
    // Error"). Đọc vào bộ nhớ thì gửi đúng bản đã chọn, không còn phụ thuộc file trên đĩa.
    from(snapshot(file))
      .pipe(
        switchMap((data) => this.service.importFile(data)),
        finalize(() => this.uploading.set(false)),
      )
      .subscribe({
        next: (result) => {
          // Không dòng nào lỗi → đóng ngay, màn danh sách báo "Đã nhập N bản ghi."; có lỗi → ở lại hiện kết quả.
          if (result.skipped > 0) {
            this.result.set(result);
          } else {
            this.dialogRef.close(result);
          }
        },
        error: (error: unknown) => this.errorMessage.set(this.errorText(error)),
      });
  }

  /**
   * Nút Đóng / dấu × / bấm ra ngoài popup (core gọi đúng tên `handleCancel`): trả kết quả nhập (nếu có) về facade.
   * Đang gửi file thì KHÔNG đóng: backend vẫn nhập tiếp, đóng lúc này là mất kết quả nên lưới + cây không được nạp lại.
   */
  handleCancel(): void {
    if (this.uploading()) {
      return;
    }
    this.dialogRef.close(this.result());
  }

  /**
   * Câu lỗi của khung lỗi: câu backend nếu có (vd "File chưa đúng định dạng" + "Thiếu cột bắt buộc: …" / "Cột không hợp lệ:
   * …", mỗi ý một dòng); `status` 0 = trình duyệt không gửi được tới máy chủ; không có `status` = lỗi đọc file ở máy người
   * dùng (chưa hề gửi).
   */
  private errorText(error: unknown): string {
    const { status, error: body } = (error ?? {}) as { status?: number; error?: { message?: string } | null };
    if (status === undefined) {
      return this.translate.instant('qualityDocRegister.import.readFailed');
    }
    if (status === 0) {
      return this.translate.instant('qualityDocRegister.import.networkError');
    }
    return body?.message?.trim() || this.translate.instant('qualityDocRegister.import.failed');
  }
}

/** Bản sao trong bộ nhớ của tệp đã chọn (xem chú thích ở `handleImport`). */
async function snapshot(file: File): Promise<File> {
  const buffer = await file.arrayBuffer();
  return new File([buffer], file.name, { type: file.type, lastModified: file.lastModified });
}
