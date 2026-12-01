import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { CmmButtonComponent, CmmHeadingDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { ReportParameter } from '../../../report-management/dto/report-parameter.dto';
import { ParamOptionRow } from '../../dto/report-viewer.dto';
import { DynamicParamFieldComponent } from '../dynamic-param-field/dynamic-param-field.component';
import { parameterDefault, parameterRules, validateParameterRules } from '../../utils/report-parameter-rules';

/** Dữ liệu mở popup: các tham số được nhập ở popup + giá trị đang có trên màn chính. */
export interface ReportCreateDialogData {
  params: ReportParameter[];
  options: Record<string, ParamOptionRow[]>;
  values: Record<string, unknown>;
}

/**
 * Popup điều kiện "Lập báo cáo" (prototype `#modalCreate`): Đơn vị là combobox (mặc định theo bộ lọc màn chính),
 * không có Cấp đơn vị / Trạng thái, các trường kỳ báo cáo nhập lại tại đây. Đóng với giá trị đã nhập (dạng thô,
 * ngày vẫn là `Date`) để màn chính ghi ngược vào form của nó; Hủy ⇒ `null`.
 *
 * Không inject service nào của route: `CommonDialogService` dựng dialog từ injector gốc.
 */
@Component({
  selector: 'cdtnn-report-create-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmButtonComponent,
    DynamicParamFieldComponent,
  ],
  templateUrl: './report-create-dialog.component.html',
  styleUrl: '../../../shared/styles/report-form-dialog.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportCreateDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);
  readonly data = inject(DynamicDialogConfig).data as ReportCreateDialogData;

  readonly form: FormGroup = this.buildForm();
  validationMessage: string | null = null;

  handleSubmit(): void {
    this.validationMessage = validateParameterRules(this.data.params, this.form.getRawValue(), 'create');
    if (this.validationMessage) { return; }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.dialogRef.close(this.form.getRawValue());
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  private buildForm(): FormGroup {
    const group = this.fb.group({});
    this.data.params.forEach((param) => {
      const validators = param.required === 1 ? [Validators.required] : [];
      group.addControl(param.hiddenName, this.fb.control(this.data.values[param.hiddenName] ?? null, validators));
    });
    for (const param of this.data.params) {
      group.get(param.hiddenName)?.valueChanges.subscribe(() => {
        for (const child of this.data.params.filter((p) => parameterRules(p).periodParam === param.hiddenName)) {
          group.get(child.hiddenName)?.setValue(parameterDefault(child, group.getRawValue()) ?? null, { emitEvent: false });
        }
      });
    }
    return group;
  }
}
