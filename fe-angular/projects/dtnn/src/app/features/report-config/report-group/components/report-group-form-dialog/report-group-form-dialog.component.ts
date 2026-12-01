import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  ValidationDirective,
  CmmTextareaDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { SelectOption } from '../../../shared/dto/report-shared.dto';
import {
  buildStatusOptions,
  handleReportCodeTyping,
  normalizeReportCode,
  REPORT_CODE_PATTERN,
  REPORT_STATUS,
} from '../../../shared/constants/report-shared.const';
import { REPORT_GROUP_MAX_LENGTH } from '../../constants/report-group.const';
import { ReportGroupFormDialogData, ReportGroupRequest } from '../../dto/report-group.dto';
import { ReportGroupService } from '../../services/report-group.service';

@Component({
  selector: 'cdtnn-report-group-form-dialog',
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
    CmmTextareaDirective,
  ],
  templateUrl: './report-group-form-dialog.component.html',
  styleUrl: '../../../shared/styles/report-form-dialog.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportGroupFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(ReportGroupService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly feedback = inject(CrudFeedbackService);

  private readonly dialogData = this.dialogConfig.data as ReportGroupFormDialogData | undefined;
  readonly mode = this.dialogData?.mode ?? 'add';
  readonly editData = this.dialogData?.editData;
  readonly isEdit = this.mode === 'edit';

  readonly maxLength = REPORT_GROUP_MAX_LENGTH;
  readonly statusOptions = buildStatusOptions((key) => this.translate.instant(key));

  readonly submitting = signal(false);
  readonly loadingParents = signal(true);
  readonly parentOptions = signal<SelectOption<number>[]>([]);

  readonly title = this.isEdit ? 'reportGroup.form.editTitle' : 'reportGroup.form.addTitle';

  readonly form = this.fb.group({
    code: [{ value: '', disabled: this.isEdit }, [Validators.required, Validators.pattern(REPORT_CODE_PATTERN)]],
    name: ['', Validators.required],
    parentId: [null as number | null],
    description: [''],
    status: [REPORT_STATUS.ACTIVE as number, Validators.required],
  });

  ngOnInit(): void {
    this.applyInitialData();
    this.loadParentOptions();
  }

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const raw = this.form.getRawValue();
    if (
      raw.status === REPORT_STATUS.ACTIVE &&
      raw.parentId != null &&
      !this.parentOptions().some((option) => option.value === raw.parentId)
    ) {
      this.feedback.showWarning('reportGroup.validation.parentNotActive');
      return;
    }

    const payload: ReportGroupRequest = {
      reportGroupId: this.isEdit ? this.editData?.reportGroupId : undefined,
      code: normalizeReportCode(raw.code ?? ''),
      name: raw.name?.trim() ?? '',
      parentId: raw.parentId ?? null,
      description: raw.description?.trim() || undefined,
      status: raw.status ?? REPORT_STATUS.ACTIVE,
    };

    this.submitting.set(true);
    const request = this.isEdit ? this.service.update(payload) : this.service.create(payload);
    request.subscribe({
      next: (result) => {
        this.submitting.set(false);
        this.dialogRef.close(result);
      },
      error: () => this.submitting.set(false),
    });
  }

  handleCancel(): void {
    const close = () => this.dialogRef.close(null);
    if (!this.form.dirty) {
      close();
      return;
    }
    this.feedback.confirmDiscardChanges(close);
  }

  handleCodeInput(event: Event): void {
    handleReportCodeTyping(event, (value) => this.form.controls.code.setValue(value));
  }

  private applyInitialData(): void {
    if (!this.editData) {
      return;
    }
    this.form.patchValue({
      code: this.editData.code,
      name: this.editData.name,
      parentId: this.editData.parentId ?? null,
      description: this.editData.description ?? '',
      status: this.editData.status,
    });
  }

  /**
   * Nạp danh sách nhóm cha.
   *
   * Loại chính nhóm đang sửa ra khỏi danh sách để không tự trỏ vào mình. Vòng lặp SÂU hơn
   * (cha là con-cháu của chính nó) do backend chặn — FE không giữ đủ cây để tự kiểm.
   */
  private loadParentOptions(): void {
    this.loadingParents.set(true);
    this.service.getOptions().subscribe({
      next: (rows) => {
        this.parentOptions.set(
          rows
            .filter((row) => row.id !== this.editData?.reportGroupId)
            .map((row) => ({ label: `${row.code} - ${row.name}`, value: row.id })),
        );
        this.loadingParents.set(false);
      },
      error: () => this.loadingParents.set(false),
    });
  }
}
