import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CdtnnFileUploadComponent,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmTextDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { RadioButtonModule } from 'primeng/radiobutton';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import {
  NO_APPROVAL_METHOD_MESSAGE,
  SIGN_METHOD_LABEL,
  type SignMethod,
  type SubmitMode,
} from '@features/document-dynamic/dto/doc-approval-methods.dto';
import { toApiDate } from '@utils/format-date';
import type { QualitySubmitRequest } from '../../dto/quality-common.dto';

type FormMode = 'INTERNAL' | 'EXTERNAL' | 'EXT_SYSTEM';

/** Tùy chọn mở popup — truyền qua `data` của `DynamicDialogConfig`. */
export interface SubmitApprovalDialogData {
  /**
   * Cho chọn tệp văn bản phê duyệt ngay trong popup khi Gửi duyệt bên ngoài (đặc tả BB bàn giao hồ
   * sơ: Số văn bản · Ngày phê duyệt · Tải lên). Mặc định tắt — màn khác vẫn upload ở khối đính kèm.
   */
  allowFile?: boolean;
  /** Số ký tự tối đa của Số văn bản; bỏ trống = 50 như cũ (md 08 QLCL: 100). */
  extApprovalNoMaxLength?: number;
  /** Định dạng nhận của ô Tải lên; bỏ trống = .pdf .doc .docx .jpg .jpeg .png như cũ (md 08 QLCL: .pdf .jpg .jpeg .png). */
  fileAccept?: string;
  /** Placeholder ô Số văn bản (md 08: "Nhập số văn bản"); bỏ trống = không có. */
  extApprovalNoPlaceholder?: string;
  /** Ghi chú dưới ô Tải lên (md 08: "Tải lên văn bản phê duyệt"); bỏ trống = không có. */
  uploadHint?: string;
  /** Thiếu trường của Gửi duyệt bên ngoài chỉ tô viền đỏ, không hiện câu báo (md 08); mặc định hiện câu báo như cũ. */
  silentErrors?: boolean;
  /** Icon nút Hủy (prototype md 08: "pi pi-times"); bỏ trống = không có icon. */
  cancelIcon?: string;
  /**
   * Chỉ chứng từ động truyền (rule ACTION_POLICY): hình thức gửi duyệt được hiện. Không truyền = hiện cả 2 như cũ;
   * `EXT_SYSTEM` + `EXTERNAL` = chọn giữa "Gửi Quản lý văn bản" và "Bên ngoài"; rỗng = không gửi duyệt được (báo {@link NO_APPROVAL_METHOD_MESSAGE}, khoá nút Xác nhận); 1 phần tử = ẩn nút chọn.
   */
  submitModes?: SubmitMode[];
  /** Loại chữ ký số cho "Trong hệ thống" — >1 phần tử mới hiện ô "Loại chữ ký số". */
  signMethods?: SignMethod[];
  /** Loại chữ ký số chọn sẵn. */
  defaultSignMethod?: SignMethod | null;
}

/**
 * Popup "Hình thức gửi duyệt".
 *
 * Trong hệ thống → Chờ duyệt (đi luồng ký nội bộ). Bên ngoài → bắt buộc Số văn bản + Ngày phê duyệt
 * (+ tệp scan nếu `allowFile`), backend chuyển thẳng Đã duyệt. Kết quả trả về là
 * {@link QualitySubmitRequest}; tệp (nếu có) đi kèm ở `file` để facade upload rồi gửi `documentId`.
 */
@Component({
  selector: 'dtnn-submit-approval-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    RadioButtonModule,
    CmmHeadingDirective,
    CmmInputText,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CdtnnFileUploadComponent,
    CmmTextDirective,
    ValidationDirective,
    ConfigSelectComponent,
  ],
  templateUrl: './submit-approval-dialog.component.html',
  styleUrl: './submit-approval-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SubmitApprovalDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly options = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as SubmitApprovalDialogData;

  readonly allowFile = !!this.options.allowFile;
  readonly extApprovalNoMaxLength = this.options.extApprovalNoMaxLength ?? 50;
  readonly fileAccept = this.options.fileAccept ?? '.pdf,.doc,.docx,.jpg,.jpeg,.png';
  readonly extApprovalNoPlaceholder = this.options.extApprovalNoPlaceholder ?? '';
  readonly uploadHint = this.options.uploadHint ?? '';
  readonly silentErrors = !!this.options.silentErrors;
  readonly cancelIcon = this.options.cancelIcon ?? '';

  /** Hình thức hiện được; `null` = màn không truyền ⇒ cả 2 như cũ. `EXT_SYSTEM` không có form riêng nên bỏ. */
  readonly modes: FormMode[] | null = this.options.submitModes
    ? this.options.submitModes.filter((m): m is FormMode => m === 'INTERNAL' || m === 'EXTERNAL' || m === 'EXT_SYSTEM')
    : null;
  readonly noMethodMessage = NO_APPROVAL_METHOD_MESSAGE;
  readonly blocked = this.modes?.length === 0;
  readonly showInternal = !this.modes || this.modes.includes('INTERNAL');
  /** Loại ký qua QLVB có cả "Bên ngoài": radio "Gửi Quản lý văn bản" (chọn sẵn). */
  readonly showExtSystem = !!this.modes?.includes('EXT_SYSTEM');
  readonly showExternal = !this.modes || this.modes.includes('EXTERNAL');
  /** Ẩn nút chọn khi chỉ còn 1 hình thức. */
  readonly showModeChoice = !this.modes || this.modes.length > 1;
  readonly signMethods = this.options.signMethods ?? [];
  readonly signMethodOptions = this.signMethods.map((m) => ({ value: m, label: SIGN_METHOD_LABEL[m] }));

  readonly form = this.fb.group({
    signSubmitMode: [(this.modes?.[0] ?? 'INTERNAL') as FormMode, Validators.required],
    signMethod: [
      (this.options.defaultSignMethod ?? this.signMethods[0] ?? null) as SignMethod | null,
    ],
    extApprovalNo: [''],
    extApprovalDate: [null as Date | null],
  });

  readonly isExternal = signal(this.modes?.[0] === 'EXTERNAL');
  readonly file = signal<File | null>(null);
  /** Gửi duyệt bên ngoài mà chưa chọn tệp văn bản phê duyệt — báo lỗi ngay dưới ô Tải lên. */
  readonly fileError = signal(false);

  constructor() {
    // Chỉ còn "Bên ngoài": nút chọn bị ẩn nên không ai bấm — áp ràng buộc bắt buộc ngay từ đầu.
    if (this.isExternal()) {
      this.handleModeChange();
    }
  }

  handleModeChange(): void {
    const external = this.form.controls.signSubmitMode.value === 'EXTERNAL';
    this.isExternal.set(external);
    const no = this.form.controls.extApprovalNo;
    const date = this.form.controls.extApprovalDate;
    if (external) {
      no.setValidators(Validators.required);
      date.setValidators(Validators.required);
    } else {
      no.clearValidators();
      date.clearValidators();
      no.setValue('');
      date.setValue(null);
      this.file.set(null);
      this.fileError.set(false);
    }
    no.updateValueAndValidity();
    date.updateValueAndValidity();
  }

  /** Danh sách cho vùng tải tệp của core (một tệp: chọn tệp mới thì thay tệp cũ; bỏ tệp bằng nút xoá của vùng đó). */
  readonly fileList = computed<File[]>(() => {
    const file = this.file();
    return file ? [file] : [];
  });

  handleFilesChange(files: File[]): void {
    this.file.set(files[0] ?? null);
    this.fileError.set(false);
  }

  /** Tệp là trường bắt buộc thứ ba của Gửi duyệt bên ngoài (chỉ khi màn gọi cho phép tải tệp). */
  private readonly needsFile = (): boolean => this.allowFile && this.isExternal();

  /** Ô "Loại chữ ký số": chỉ khi trình trong hệ thống và chứng từ có >1 hình thức. */
  readonly showSignMethod = computed(() => !this.isExternal() && this.signMethods.length > 1);

  handleSubmit(): void {
    if (this.blocked) {
      return;
    }
    const missingFile = this.needsFile() && !this.file();
    if (this.form.invalid || missingFile) {
      this.form.markAllAsTouched();
      this.fileError.set(missingFile);
      return;
    }
    const raw = this.form.getRawValue();
    const extSystem = raw.signSubmitMode === 'EXT_SYSTEM';
    // EXT_SYSTEM không có mode riêng ở BE: gửi INTERNAL như cũ, BE tự chuyển QLVB theo EXT_SIGN_ENDPOINT.
    const result: QualitySubmitRequest & { signMethod?: SignMethod; file?: File | null; extSystem?: boolean } = {
      signSubmitMode: raw.signSubmitMode === 'EXTERNAL' ? 'EXTERNAL' : 'INTERNAL',
      ...(extSystem ? { extSystem: true } : {}),
      ...(raw.signSubmitMode === 'INTERNAL' && raw.signMethod ? { signMethod: raw.signMethod } : {}),
      extApprovalNo: raw.extApprovalNo?.trim() || null,
      extApprovalDate: toApiDate(raw.extApprovalDate),
      file: this.allowFile && this.isExternal() ? this.file() : null,
    };
    this.dialogRef.close(result);
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }
}
