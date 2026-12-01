import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  type CmmSelectProps,
  CmmTextDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { QualityOption } from '../../../shared/dto/quality-common.dto';
import type { PreservationSignDialogData, PreservationSignMode } from '../../dto/preservation-book.dto';

/** Khóa i18n tiêu đề + nút xác nhận theo từng loại ký số của Sổ theo dõi bảo quản. */
const SIGN_LABELS: Record<PreservationSignMode, { title: string; confirm: string }> = {
  book: { title: 'qualityWorkflow.sign.title', confirm: 'qualityWorkflow.sign.submit' },
  log: { title: 'qualityPreservationBook.sign.logTitle', confirm: 'qualityPreservationBook.sign.logConfirm' },
  submit: { title: 'qualityWorkflow.sign.submitTitle', confirm: 'qualityWorkflow.sign.submitConfirm' },
  approve: { title: 'qualityWorkflow.sign.title', confirm: 'qualityWorkflow.sign.submit' },
};

/**
 * Popup ký số của phân hệ chất lượng — 4 chế độ, đặc tả `So-bao-quan.md` / `bao-hanh-vt-tb.md`:
 *
 * - `book` — **"Phê duyệt — Ký số"** bìa sổ: dòng hướng dẫn · "Chứng từ: <Số sổ>" · Loại chữ ký số (USB Token) ·
 *   Chứng thư số (khóa) · Mã PIN bắt buộc; mỗi lần ký ghi nhận 1 chân ký.
 * - `log` — **"Ký số ghi chép"** một dòng nhật ký: chỉ nhập Mã PIN, nút "Xác nhận ký".
 * - `submit` — **"Gửi duyệt — Ký số"**: người lập ký khi Gửi duyệt trong hệ thống — Loại chữ ký số · Chứng thư số · Mã PIN
 *   bắt buộc, nút "Ký số và gửi duyệt".
 * - `approve` — **"Phê duyệt — Ký số"** của chứng từ không có dòng "Chứng từ" (VD hồ sơ bảo hành): dòng hướng dẫn do nơi
 *   gọi truyền (`hintKey`) · Loại chữ ký số · Chứng thư số · Mã PIN.
 *
 * Trả về Mã PIN đã cắt khoảng trắng, hoặc `null` khi đóng/Hủy. PIN chỉ bắt buộc nhập — KHÔNG verify chữ ký số thật,
 * KHÔNG lưu (App chưa có dịch vụ ký số, cùng quy ước `PinDialogComponent` dùng chung). Hai ô Loại chữ ký số / Chứng
 * thư số mỗi ô chỉ có MỘT lựa chọn: App chưa có API danh sách chứng thư số của người ký nên chưa có nguồn thật.
 *
 * Không dùng `PinDialogComponent` dùng chung vì popup đó cố định tiêu đề "Phê duyệt — Ký số" + nút "Phê duyệt" cho cả
 * ký ghi chép (tester báo 16/10) và không có hai ô chọn.
 */
@Component({
  selector: 'dtnn-preservation-sign-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
  ],
  templateUrl: './preservation-sign-dialog.component.html',
  styleUrl: './preservation-sign-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationSignDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  private readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ??
    {}) as Partial<PreservationSignDialogData>;

  readonly mode: PreservationSignMode = this.data.mode ?? 'book';
  readonly isBookMode = this.mode === 'book';
  /** 2 ô khóa Loại chữ ký số + Chứng thư số: mọi chế độ trừ ký ghi chép (chỉ Mã PIN). */
  readonly showSignFields = this.mode !== 'log';
  /** Dòng "Chứng từ: <Số sổ>" chỉ có ở phê duyệt bìa sổ. */
  readonly showDocument = this.isBookMode;
  /** Dòng hướng dẫn đầu popup: nơi gọi truyền thì theo đó; phê duyệt bìa sổ có câu riêng; gửi duyệt/ghi chép không có. */
  readonly hintKey: string | null =
    this.data.hintKey ?? (this.isBookMode ? 'qualityPreservationBook.sign.bookHint' : null);
  readonly bookNo = this.data.bookNo ?? '';
  readonly titleKey = SIGN_LABELS[this.mode].title;
  readonly confirmKey = SIGN_LABELS[this.mode].confirm;

  readonly signTypeOptions: QualityOption<string>[] = [
    { value: 'USB_TOKEN', label: this.translate.instant('qualityWorkflow.sign.typeUsbToken') },
  ];
  readonly certificateOptions: QualityOption<string>[] = [
    { value: 'DEFAULT', label: this.translate.instant('qualityWorkflow.sign.certificateDefault') },
  ];
  readonly signTypeProps = this.selectProps('preservation-sign-type', this.signTypeOptions);
  readonly certificateProps = this.selectProps('preservation-sign-certificate', this.certificateOptions);

  readonly form = this.fb.group({
    // Khóa (So-bao-quan.md, popup Phê duyệt — Ký số): mỗi ô một lựa chọn, App chưa có API chứng thư số của người ký.
    signType: [{ value: 'USB_TOKEN', disabled: true }],
    certificate: [{ value: 'DEFAULT', disabled: true }],
    pin: ['', [Validators.required, Validators.maxLength(50)]],
  });

  handleSubmit(): void {
    const pin = (this.form.getRawValue().pin ?? '').trim();
    if (!pin) {
      // PIN toàn khoảng trắng qua được `required` của Angular — xóa hẳn để ô báo đỏ thay vì đóng popup rỗng.
      this.form.controls.pin.setValue('');
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.dialogRef.close(pin);
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  private selectProps(inputId: string, options: QualityOption<string>[]): CmmSelectProps {
    return {
      inputId,
      options,
      optionLabel: 'label',
      optionValue: 'value',
      showClear: false,
      appendTo: 'body',
      fluid: true,
    };
  }
}
