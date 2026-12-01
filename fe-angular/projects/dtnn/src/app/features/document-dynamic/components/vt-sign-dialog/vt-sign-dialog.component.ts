import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CmmButtonComponent, CmmInputText } from '@cdtnn-core/ui';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';

/** Dữ liệu popup "Phê duyệt — Ký số" / "Gửi duyệt — Ký số" (md 08). */
export interface VtSignDialogData {
  /** Số biên bản — dòng "Chứng từ: <Số biên bản>". */
  docNo?: string | null;
  /** "Ký chân: <khung> (k/n)" — nối sau dòng Chứng từ như prototype; trống = không biết chân ký. */
  signLabel?: string | null;
  /** Tiêu đề; bỏ trống = "Phê duyệt — Ký số". */
  title?: string;
  /** Dòng hướng dẫn; bỏ trống = câu của Phê duyệt. */
  hint?: string;
  /** Nhãn nút ký; bỏ trống = "Ký số và phê duyệt". */
  confirmLabel?: string;
  /** Ẩn dòng "Chứng từ: …" (popup "Gửi duyệt — Ký số" của prototype không có dòng này). */
  hideDocInfo?: boolean;
}

/**
 * Popup **Phê duyệt — Ký số** theo prototype QLCL Vật tư - thiết bị (md 08): dòng hướng dẫn, Chứng từ, Loại chữ ký số và Chứng thư số
 * chỉ hiển thị (khóa), Mã PIN bắt buộc — trống thì báo ngay dưới ô và giữ popup. Trả mã PIN khi bấm "Ký số và phê duyệt", `null` khi Hủy / ×.
 * Cùng khuôn cho **Gửi duyệt — Ký số** (md 08 dòng 136–138: người lập ký chân 1 khi gửi duyệt trong hệ thống) — đổi tiêu đề, hướng dẫn, nút.
 * Chỉ là ô bắt buộc nhập ở FE như popup PIN dùng chung: không verify chữ ký số thật, không lưu PIN.
 */
@Component({
  selector: 'dtnn-vt-sign-dialog',
  standalone: true,
  imports: [FormsModule, CmmButtonComponent, CmmInputText],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-4">
      <div class="flex items-center justify-between">
        <h4 class="m-0 text-base font-bold">{{ title }}</h4>
        <cmm-button type="button" [text]="true" icon="pi pi-times" ariaLabel="Đóng" (onClick)="cancel()" />
      </div>
      <p class="m-0 text-sm text-gray-600">{{ hint }}</p>
      @if (!data.hideDocInfo) {
        <input cmmInputText type="text" readonly [fluid]="true" [value]="docInfo" aria-label="Chứng từ" />
      }
      <div class="flex flex-col gap-1">
        <label for="vt-sign-cert-type" class="text-sm">Loại chữ ký số</label>
        <select id="vt-sign-cert-type" class="vt-sign-select" disabled>
          <option selected>USB Token</option>
          <option>HSM – SIM PKI</option>
          <option>Ký số từ xa (Remote Signing)</option>
        </select>
      </div>
      <div class="flex flex-col gap-1">
        <label for="vt-sign-cert" class="text-sm">Chứng thư số</label>
        <select id="vt-sign-cert" class="vt-sign-select" disabled>
          <option selected>Nguyễn Văn A — CN=Cục DTNN, O=Ban QL Kho</option>
        </select>
      </div>
      <div class="flex flex-col gap-1">
        <label for="vt-sign-pin" class="text-sm">Mã PIN <span class="text-red-500">*</span></label>
        <input
          id="vt-sign-pin"
          cmmInputText
          type="password"
          autocomplete="off"
          maxlength="50"
          placeholder="Nhập mã PIN"
          [fluid]="true"
          [class.ng-invalid]="showError()"
          [class.ng-dirty]="showError()"
          [ngModel]="pin()"
          (ngModelChange)="onPin($event)"
          (keyup.enter)="confirm()"
        />
        @if (showError()) {
          <small class="text-red-600">⚠ Vui lòng nhập mã PIN để ký số.</small>
        }
      </div>
      <div class="flex justify-end gap-2">
        <cmm-button type="button" label="Hủy" severity="secondary" [outlined]="true" (onClick)="cancel()" />
        <cmm-button type="button" [label]="confirmLabel" icon="pi pi-pen-to-square" (onClick)="confirm()" />
      </div>
    </div>
  `,
  styles: [
    `
      .vt-sign-select {
        width: 100%;
        padding: 0.5rem 0.75rem;
        border: 1px solid var(--p-inputtext-border-color, #d0d5dd);
        border-radius: var(--p-inputtext-border-radius, 6px);
        background: var(--p-inputtext-disabled-background, #f3f4f6);
        color: var(--p-inputtext-disabled-color, #374151);
      }
    `,
  ],
})
export class VtSignDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as VtSignDialogData;

  readonly title = this.data.title || 'Phê duyệt — Ký số';
  readonly hint = this.data.hint || 'Vui lòng nhập mã PIN để ký số phê duyệt biên bản.';
  readonly confirmLabel = this.data.confirmLabel || 'Ký số và phê duyệt';
  readonly docInfo = `Chứng từ: ${this.data.docNo || ''}${this.data.signLabel ? ' — ' + this.data.signLabel : ''}`;
  readonly pin = signal('');
  readonly showError = signal(false);

  onPin(value: string): void {
    this.pin.set(value ?? '');
    if (this.pin().trim()) {
      this.showError.set(false);
    }
  }

  confirm(): void {
    const pin = this.pin().trim();
    if (!pin) {
      this.showError.set(true);
      return;
    }
    this.dialogRef.close(pin);
  }

  cancel(): void {
    this.dialogRef.close(null);
  }
}
