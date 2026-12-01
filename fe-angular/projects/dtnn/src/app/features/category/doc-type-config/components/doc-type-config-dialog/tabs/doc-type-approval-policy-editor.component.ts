import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { CmmCheckboxComponent } from '@cdtnn-core/ui';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import {
  APPROVAL_METHOD_OPTIONS,
  defaultChoices,
  readApprovalPolicy,
  writeApprovalPolicy,
} from './action-policy-approval.util';

/**
 * Ô "Tham số" của rule ACTION_POLICY: chọn "Hình thức ký/duyệt" (nhiều) + "Mặc định" (trong các hình thức ký
 * trong hệ thống đã chọn). Chỉ ghi 2 khoá `approvalMethods` / `defaultApprovalMethod`, khoá khác của JSON giữ nguyên.
 * Không khai gì = hành vi hiện tại (SIM nếu bật, ngược lại REMOTE; + duyệt bên ngoài).
 */
@Component({
  selector: 'cdtnn-doc-type-approval-policy-editor',
  standalone: true,
  imports: [CmmCheckboxComponent, ConfigSelectComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let view = policy();
    @if (!view) {
      <span class="tab-hint">Tham số không phải JSON hợp lệ — sửa lại ở dữ liệu cấu hình.</span>
    } @else {
      <div class="flex flex-col gap-1">
        <span class="tab-hint">Hình thức ký/duyệt</span>
        @for (option of options; track option.value) {
          <label class="tab-checkbox-label" [for]="'ap-' + option.value">
            <cmm-checkbox
              [value]="view.methods.includes(option.value)"
              [binary]="true"
              [inputId]="'ap-' + option.value"
              [disabled]="readonly()"
              (valueChange)="toggle(option.value, !!$event)"
            ></cmm-checkbox>
            {{ option.label }}
          </label>
          @if (option.value === 'REMOTE') {
            <span class="tab-hint remote-pin-hint">{{ remotePinHint }}</span>
          }
        }
        <span class="tab-hint">Mặc định</span>
        <cdtnn-config-select
          [value]="view.defaultMethod"
          (valueChange)="setDefault($event)"
          [options]="defaultOptions()"
          [disabled]="readonly() || !defaultOptions().length"
          placeholder="—"
        ></cdtnn-config-select>
      </div>
    }
  `,
})
export class DocTypeApprovalPolicyEditorComponent {
  readonly param = input<string | null | undefined>(null);
  readonly readonly = input(false);
  readonly paramChange = output<string>();

  readonly options = APPROVAL_METHOD_OPTIONS;
  /** Rủi ro hanx chấp nhận 27/10: máy chủ ký thay, không xác minh PIN nhập trên web. */
  readonly remotePinHint = 'Máy chủ ký thay — PIN nhập trên web không được xác minh.';
  readonly policy = computed(() => readApprovalPolicy(this.param()));
  readonly defaultOptions = computed(() => {
    const chosen = defaultChoices(this.policy()?.methods ?? []);
    return APPROVAL_METHOD_OPTIONS.filter((o) => chosen.includes(o.value)).map((o) => ({
      value: o.value as string,
      label: o.label as string,
    }));
  });

  toggle(method: string, on: boolean): void {
    const view = this.policy();
    if (!view) {
      return;
    }
    const methods = on ? [...view.methods, method] : view.methods.filter((m) => m !== method);
    this.paramChange.emit(writeApprovalPolicy(this.param(), methods, view.defaultMethod));
  }

  setDefault(value: unknown): void {
    const view = this.policy();
    if (view) {
      this.paramChange.emit(writeApprovalPolicy(this.param(), view.methods, typeof value === 'string' ? value : ''));
    }
  }
}
