import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmRadiobuttonComponent,
  CmmTextDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { toApiDate } from '@utils/format-date';
import { SIGN_SUBMIT_MODE } from '../../../shared/constants/storage.const';
import { STOCK_CARD_APPROVAL_FILE_ACCEPT, STOCK_CARD_LABEL } from '../../constants/stock-card.const';
import type { StockCardSubmitRequest } from '../../dto/stock-card-common.dto';

/** Kết quả trả về — kèm `file` để facade upload rồi gắn `documentIds` trước khi gọi `submit()`. */
export type StockCardSubmitResult = StockCardSubmitRequest & { file: File | null };

/**
 * Popup "Hình thức trình ký" RIÊNG của Thẻ kiểm kê — bản sao có sửa của
 * `quality/shared/components/submit-approval-dialog` (KHÔNG sửa component dùng chung vì nó còn
 * được `preservation-book`/`maintenance` dùng lại nguyên bản, theo yêu cầu của người dùng).
 *
 * Khác bản gốc: bỏ tuỳ chọn `allowFile` — Thẻ kiểm kê LUÔN cho chọn file khi "Bên ngoài" và LUÔN
 * bắt buộc chọn file trước khi xác nhận (`the-kiem-ke.md` §"Popup luồng duyệt": "Số văn bản, Ngày
 * phê duyệt, File — cả 3 bắt buộc"; đúng `readHtkExternal()` của prototype `qlnk-approval-common.js`).
 */
@Component({
  selector: 'dtnn-stock-card-submit-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmRadiobuttonComponent,
    CmmHeadingDirective,
    CmmInputText,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
  ],
  templateUrl: './stock-card-submit-dialog.component.html',
  styleUrl: './stock-card-submit-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockCardSubmitDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);

  readonly label = STOCK_CARD_LABEL;
  readonly mode = SIGN_SUBMIT_MODE;
  readonly fileAccept = STOCK_CARD_APPROVAL_FILE_ACCEPT;

  readonly form = this.fb.group({
    signSubmitMode: [SIGN_SUBMIT_MODE.INTERNAL as StockCardSubmitRequest['signSubmitMode'], Validators.required],
    extApprovalNo: [''],
    extApprovalDate: [null as Date | null],
  });

  readonly isExternal = signal(false);
  readonly file = signal<File | null>(null);
  /** Bấm Xác nhận mà chưa chọn file (Bên ngoài) thì bật cờ này để hiện lỗi. */
  readonly fileMissing = signal(false);

  handleModeChange(): void {
    const external = this.form.controls.signSubmitMode.value === SIGN_SUBMIT_MODE.EXTERNAL;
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
      this.fileMissing.set(false);
    }
    no.updateValueAndValidity();
    date.updateValueAndValidity();
  }

  handleFileChange(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.file.set(input.files?.[0] ?? null);
    this.fileMissing.set(false);
  }

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    if (this.isExternal()) {
      if (!this.file()) {
        this.fileMissing.set(true);
        return;
      }
    }
    const raw = this.form.getRawValue();
    const result: StockCardSubmitResult = {
      signSubmitMode: raw.signSubmitMode ?? SIGN_SUBMIT_MODE.INTERNAL,
      extApprovalNo: raw.extApprovalNo?.trim() || null,
      extApprovalDate: toApiDate(raw.extApprovalDate),
      file: this.isExternal() ? this.file() : null,
    };
    this.dialogRef.close(result);
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }
}
