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

/** Chứng thư số mẫu của prototype `modalQlNkKySo` (đầu danh sách) — App chưa có API chứng thư số của người ký. */
const CERTIFICATE_SAMPLE = 'Nguyễn Văn A — CN=Cục DTNN, O=Ban QL Kho';

/** Dữ liệu truyền vào popup: số phiếu của thẻ đang phê duyệt (hiện ở ô Chứng từ, chỉ đọc). */
export interface BinCardPinDialogData {
  documentNo?: string | null;
}

/**
 * Popup "Phê duyệt — Ký số" theo prototype: gợi ý · khung Chứng từ · Loại chữ ký số (USB Token) · Chứng thư số · Mã PIN.
 * Chỉ Mã PIN bắt buộc không rỗng, KHÔNG verify chữ ký số thật, KHÔNG lưu PIN. Hai ô chọn mỗi ô chỉ có MỘT lựa
 * chọn vì App chưa có API danh sách chứng thư số của người ký (cùng cách popup ký số Sổ theo dõi bảo quản).
 * Dùng lại các khóa `qualityWorkflow.sign.*` đã có.
 */
@Component({
  selector: 'dtnn-bin-card-pin-dialog',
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
  templateUrl: './bin-card-pin-dialog.component.html',
  styleUrl: './bin-card-pin-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BinCardPinDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  private readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as BinCardPinDialogData;

  readonly documentNo = this.data.documentNo ?? '';
  readonly documentLabel = this.translate.instant('qualityWorkflow.sign.binCardLabel');
  readonly signTypeProps = this.selectProps('bin-card-sign-type', this.translate.instant('qualityWorkflow.sign.typeUsbToken'), 'USB_TOKEN');
  readonly certificateProps = this.selectProps('bin-card-sign-certificate', CERTIFICATE_SAMPLE, 'DEFAULT');

  /** Hai ô chọn khóa (prototype: `<select disabled>`) — chỉ để hiển thị, chưa có nguồn thật. */
  readonly form = this.fb.group({
    signType: [{ value: 'USB_TOKEN', disabled: true }],
    certificate: [{ value: 'DEFAULT', disabled: true }],
    pin: ['', [Validators.required, Validators.maxLength(50)]],
  });

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.dialogRef.close(this.form.getRawValue().pin?.trim() ?? '');
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  private selectProps(inputId: string, label: string, value: string): CmmSelectProps {
    return {
      inputId,
      options: [{ value, label }],
      optionLabel: 'label',
      optionValue: 'value',
      showClear: false,
      appendTo: 'body',
      fluid: true,
    };
  }
}
