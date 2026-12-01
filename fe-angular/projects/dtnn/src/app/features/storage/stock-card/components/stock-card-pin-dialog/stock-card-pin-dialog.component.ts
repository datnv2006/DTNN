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
import type { StockCardDocDialogData } from '../../dto/stock-card-common.dto';

/** Chứng thư số mẫu của prototype `modalQlNkKySo` (đầu danh sách) — App chưa có API chứng thư số của người ký. */
const CERTIFICATE_SAMPLE = 'Nguyễn Văn A — CN=Cục DTNN, O=Ban QL Kho';

/**
 * Popup "Phê duyệt — Ký số" theo prototype `modalQlNkKySo`: gợi ý · khung Chứng từ · Loại chữ ký số (USB Token) ·
 * Chứng thư số · Mã PIN. Chỉ Mã PIN bắt buộc không rỗng, KHÔNG verify chữ ký số thật, KHÔNG lưu PIN. Hai ô chọn bị
 * khóa (prototype: `<select disabled>`) — App chưa có API danh sách chứng thư số của người ký.
 */
@Component({
  selector: 'dtnn-stock-card-pin-dialog',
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
  templateUrl: './stock-card-pin-dialog.component.html',
  styleUrl: './stock-card-pin-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockCardPinDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  private readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as StockCardDocDialogData;

  readonly documentSummary = this.data.documentSummary ?? '';
  readonly documentLabel = this.translate.instant('qualityWorkflow.sign.stockCardLabel');
  readonly signTypeProps = this.selectProps(
    'stock-card-sign-type',
    this.translate.instant('qualityWorkflow.sign.typeUsbToken'),
    'USB_TOKEN',
  );
  readonly certificateProps = this.selectProps('stock-card-sign-certificate', CERTIFICATE_SAMPLE, 'DEFAULT');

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
