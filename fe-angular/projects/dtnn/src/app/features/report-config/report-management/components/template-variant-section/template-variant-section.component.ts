import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, Input, OnInit, signal, TemplateRef, ViewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmInputText,
  ColumnDefinition,
  CmmTextDirective,
  CmmTextareaDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { REPORT_STATUS } from '../../../shared/constants/report-shared.const';
import {
  JRXML_FILE_ACCEPT,
  REPORT_TEMPLATE_MAX_LENGTH,
} from '../../constants/report-management.const';
import { ReportTemplate, ReportTemplateRequest } from '../../dto/report-parameter.dto';
import { ReportParameterService } from '../../services/report-parameter.service';
import { TEMPLATE_VARIANT_COLUMNS } from './template-variant-section.const';

/**
 * Quản lý **biến thể template** của một báo cáo (tab trong dialog thiết kế).
 *
 * <p>Một báo cáo có thể có nhiều mẫu in; chọn mẫu nào do biểu thức MVEL `scriptApply` quyết định
 * lúc chạy. Danh sách KHÔNG kèm nội dung `.jrxml` (payload nhẹ) — bấm Sửa mới nạp nội dung.</p>
 */
@Component({
  selector: 'cdtnn-template-variant-section',
  standalone: true,
  imports: [
    CmmTextareaDirective,
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmInputText,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
    CDTNNTableModule,
    RowActionsComponent,
  ],
  templateUrl: './template-variant-section.component.html',
  styleUrl: './template-variant-section.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TemplateVariantSectionComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(ReportParameterService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly feedback = inject(CrudFeedbackService);

  @Input({ required: true }) reportConfigId!: number;

  readonly maxLength = REPORT_TEMPLATE_MAX_LENGTH;
  readonly activeStatus = REPORT_STATUS.ACTIVE;
  readonly fileAccept = JRXML_FILE_ACCEPT;

  readonly variants = signal<ReportTemplate[]>([]);
  readonly loading = signal(false);
  readonly submitting = signal(false);
  /** Id biến thể đang sửa; `null` = đang thêm mới. */
  readonly editingId = signal<number | null>(null);
  readonly templateFileName = signal('');

  readonly form = this.fb.group({
    name: ['', Validators.required],
    scriptApply: ['', Validators.required],
    designTemplate: [''],
  });

  @ViewChild('scriptApplyColTemplate', { static: true }) scriptApplyColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  columns: ColumnDefinition[][] = [];

  ngOnInit(): void {
    this.columns = TEMPLATE_VARIANT_COLUMNS(this.scriptApplyColTemplate, this.actionColTemplate);
    this.loadVariants();
  }

  handleEdit(row: ReportTemplate): void {
    this.editingId.set(row.reportTemplateId);
    this.form.patchValue({ name: row.name, scriptApply: row.scriptApply, designTemplate: '' });
    this.templateFileName.set('');
    // Nạp nội dung .jrxml của biến thể để người dùng sửa trực tiếp.
    // Backend bọc trong `{ designTemplate }` — lấy thẳng `content` sẽ đổ object vào textarea.
    this.service.getTemplateContent(row.reportTemplateId).subscribe({
      next: (payload) => this.form.controls.designTemplate.setValue(payload?.designTemplate ?? ''),
      error: () => this.toastService.error(this.translate.instant('reportTemplate.message.loadFailed')),
    });
  }

  handleCancelEdit(): void {
    const reset = () => this.resetForm();
    if (this.form.dirty) {
      this.feedback.confirmDiscardChanges(reset);
      return;
    }
    reset();
  }

  private resetForm(): void {
    this.editingId.set(null);
    this.form.reset({ name: '', scriptApply: '', designTemplate: '' });
    this.templateFileName.set('');
  }

  handleTemplateFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) {
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      this.form.controls.designTemplate.setValue(typeof reader.result === 'string' ? reader.result : '');
      this.form.controls.designTemplate.markAsDirty();
      this.templateFileName.set(file.name);
    };
    reader.onerror = () =>
      this.feedback.showLocalError('reportConfig.message.readTemplateFailed');
    reader.readAsText(file, 'UTF-8');
    input.value = '';
  }

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const editingId = this.editingId();
    const currentStatus =
      this.variants().find((variant) => variant.reportTemplateId === editingId)?.status ?? REPORT_STATUS.ACTIVE;
    const raw = this.form.getRawValue();
    const content = raw.designTemplate ?? '';

    // Thêm mới BẮT BUỘC có nội dung .jrxml; sửa mà để trống = giữ nguyên file cũ.
    if (!(editingId || content)) {
      this.toastService.error(this.translate.instant('reportTemplate.message.jrxmlRequired'));
      return;
    }

    const payload: ReportTemplateRequest = {
      reportTemplateId: editingId ?? undefined,
      reportConfigId: this.reportConfigId,
      name: raw.name?.trim() ?? '',
      scriptApply: raw.scriptApply?.trim() ?? '',
      designTemplate: content || null,
      status: currentStatus,
    };

    this.submitting.set(true);
    const request = editingId ? this.service.updateTemplate(payload) : this.service.createTemplate(payload);
    request.subscribe({
      next: () => {
        this.submitting.set(false);
        this.toastService.success(
          this.translate.instant(
            editingId ? 'reportTemplate.message.updateSuccess' : 'reportTemplate.message.createSuccess',
          ),
        );
        this.form.markAsPristine();
        this.handleCancelEdit();
        this.loadVariants();
      },
      error: () => this.submitting.set(false),
    });
  }

  hasUnsavedChanges(): boolean {
    return this.form.dirty;
  }

  handleDelete(row: ReportTemplate): void {
    if (Number(row.status) !== REPORT_STATUS.ACTIVE) {
      this.feedback.showWarning('common.recordInactive');
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('reportTemplate.message.deleteTitle'),
        description: this.translate.instant('reportTemplate.message.deleteConfirm', { name: row.name }),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.delete',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          this.service.deleteTemplate(row.reportTemplateId).subscribe({
            next: () => {
              dialogRef.close(true);
              this.toastService.success(this.translate.instant('common.recordInactive'));
              this.loadVariants();
            },
            // Lỗi HTTP đã có toast từ AppInterceptor (Rule §6) -> chỉ cần đóng hộp thoại.
            error: () => dialogRef.close(false),
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  private loadVariants(): void {
    this.loading.set(true);
    this.service.listTemplates(this.reportConfigId).subscribe({
      next: (rows) => {
        this.variants.set(rows ?? []);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
