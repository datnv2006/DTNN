import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CmmButtonComponent, CmmHeadingDirective, CmmTextDirective } from '@cdtnn-core/ui';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { SIGN_METHOD_LABEL, type SignMethod } from '../../dto/doc-approval-methods.dto';

export interface SignMethodDialogData {
  methods: SignMethod[];
  defaultMethod?: SignMethod | null;
}

/** Hộp "Loại chữ ký số" khi Phê duyệt mà chứng từ có >1 hình thức. Đóng trả {@link SignMethod} đã chọn, hoặc `null`. */
@Component({
  selector: 'dtnn-sign-method-dialog',
  standalone: true,
  imports: [CmmButtonComponent, CmmHeadingDirective, CmmTextDirective, ConfigSelectComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex flex-col gap-4">
      <div class="flex flex-row justify-between items-center">
        <h4 cmmHeading class="m-0">Phê duyệt</h4>
        <cmm-button type="button" [text]="true" icon="pi pi-times" ariaLabel="close" (onClick)="cancel()" />
      </div>
      <div class="field flex flex-col gap-2">
        <label for="signMethodPick">
          <span cmmText size="small">Loại chữ ký số</span>
          <span cmmText size="small" class="text-red-500">*</span>
        </label>
        <cdtnn-config-select [value]="selected()" (valueChange)="selected.set($event ?? null)" [options]="options" />
      </div>
      <div class="flex flex-row gap-2 justify-end">
        <cmm-button type="button" label="Hủy" severity="secondary" (onClick)="cancel()" />
        <cmm-button type="button" label="Tiếp tục" icon="pi pi-check" [disabled]="!selected()" (onClick)="confirm()" />
      </div>
    </div>
  `,
})
export class SignMethodDialogComponent {
  private readonly ref = inject(DynamicDialogRef);
  private readonly data = (inject(DynamicDialogConfig).data ?? { methods: [] }) as SignMethodDialogData;

  readonly options = this.data.methods.map((m) => ({ value: m, label: SIGN_METHOD_LABEL[m] }));
  readonly selected = signal<SignMethod | null>(this.data.defaultMethod ?? this.data.methods[0] ?? null);

  confirm(): void {
    this.ref.close(this.selected());
  }

  cancel(): void {
    this.ref.close(null);
  }
}
