import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CmmButtonComponent, CmmHeadingDirective, CmmInputText, CmmTextDirective } from '@cdtnn-core/ui';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { PIN_MAX_LENGTH, validatePin } from '../../utils/sim-sign-pin.util';

export interface SimSignPinDialogData {
  /** Chủ thể chứng thư (`simCertificate.subject`); không có thì hiện "chưa kiểm tra". */
  subject?: string | null;
}

/**
 * Popup "Phê duyệt — Ký số" khi `pinOnWeb=true` (prototype). Trả về mã PIN (đã trim) hoặc `null` khi hủy.
 * PIN chỉ nằm trong ô nhập; đóng popup là xoá khỏi ô, không lưu ở storage, không log.
 */
@Component({
  selector: 'dtnn-sim-sign-pin-dialog',
  standalone: true,
  imports: [FormsModule, CmmButtonComponent, CmmHeadingDirective, CmmInputText, CmmTextDirective],
  templateUrl: './sim-sign-pin-dialog.component.html',
  styleUrl: './sim-sign-pin-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SimSignPinDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as SimSignPinDialogData;

  readonly maxLength = PIN_MAX_LENGTH;
  readonly subject = this.data.subject?.trim() || 'Chưa kiểm tra chứng thư';
  readonly pin = signal('');
  readonly error = signal<string | null>(null);

  handleSubmit(): void {
    const message = validatePin(this.pin());
    if (message) {
      this.error.set(message);
      return;
    }
    const value = this.pin().trim();
    this.pin.set('');
    this.dialogRef.close(value);
  }

  onPinInput(value: string): void {
    this.pin.set(value);
    if (this.error()) {
      this.error.set(null);
    }
  }

  handleCancel(): void {
    this.pin.set('');
    this.dialogRef.close(null);
  }
}
