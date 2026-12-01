import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, type OnInit, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmCheckboxComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextareaDirective,
  CmmTextDirective,
  StatusBadgeDirective,
  ToastService,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import {
  CLICK_ACTION_OPTIONS,
  CLICK_ACTIONS_REQUIRE_TARGET,
  DATA_TYPE_OPTIONS,
  DOC_FIELD_KEY_ACTIVE,
  SOURCE_KIND_OPTIONS,
  STORAGE_OPTIONS,
  STORAGE_REQUIRES_LINK_TYPE,
} from '../../constants/doc-field-key.const';
import type { DocFieldKeyDto, DocFieldKeyFormDialogData, DocFieldKeyUsage } from '../../dto/doc-field-key.dto';
import { DocFieldKeyService } from '../../services/doc-field-key.service';

@Component({
  selector: 'cdtnn-doc-field-key-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmCheckboxComponent,
    CmmButtonComponent,
    CmmTextareaDirective,
    ValidationDirective,
    StatusBadgeDirective,
  ],
  templateUrl: './doc-field-key-form-dialog.component.html',
  styleUrl: './doc-field-key-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocFieldKeyFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(DocFieldKeyService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly toastService = inject(ToastService);

  private readonly dialogData = this.dialogConfig.data as DocFieldKeyFormDialogData | undefined;

  readonly mode = this.dialogData?.mode ?? 'add';
  readonly editData = this.dialogData?.editData;
  readonly isEdit = this.mode === 'edit';
  readonly isView = this.mode === 'view' || this.editData?.status === 0;

  readonly submitting = signal(false);
  readonly usedBy = signal<DocFieldKeyUsage[]>([]);
  readonly loadingUsedBy = signal(false);

  readonly title = this.dialogTitle();

  private dialogTitle(): string {
    if (this.isView) {
      return 'docFieldKey.form.viewTitle';
    }
    return this.isEdit ? 'docFieldKey.form.editTitle' : 'docFieldKey.form.addTitle';
  }

  readonly dataTypeOptions = DATA_TYPE_OPTIONS.map((opt) => ({
    value: opt.value,
    label: this.translate.instant(opt.label),
  }));

  readonly storageOptions = STORAGE_OPTIONS.map((opt) => ({
    value: opt.value,
    label: this.translate.instant(opt.label),
  }));

  readonly sourceKindOptions = [
    { label: this.translate.instant('docFieldKey.sourceKind.none'), value: '' },
    ...SOURCE_KIND_OPTIONS.map((opt) => ({ value: opt.value, label: this.translate.instant(opt.label) })),
  ];

  readonly clickActionOptions = [
    { label: this.translate.instant('docFieldKey.clickAction.none'), value: '' },
    ...CLICK_ACTION_OPTIONS.map((opt) => ({ value: opt.value, label: this.translate.instant(opt.label) })),
  ];

  readonly linkTypeOptions = [
    { label: this.translate.instant('docFieldKey.field.linkTypeNone'), value: '' },
    ...(this.dialogData?.linkTypeOptions ?? []),
  ];

  readonly statusOptions = [
    { label: this.translate.instant('docFieldKey.status.active'), value: DOC_FIELD_KEY_ACTIVE },
    { label: this.translate.instant('docFieldKey.status.inactive'), value: 0 },
  ];

  readonly form = this.fb.group({
    fieldKey: [{ value: '', disabled: this.isView }, [Validators.required, Validators.maxLength(60)]],
    labelVi: [{ value: '', disabled: this.isView }, [Validators.required, Validators.maxLength(255)]],
    dataType: [{ value: 'STRING', disabled: this.isView }, Validators.required],
    storage: [{ value: 'ATTR', disabled: this.isView }, Validators.required],
    linkType: [{ value: '', disabled: this.isView }],
    sourceKind: [{ value: '', disabled: this.isView }],
    sourceRef: [{ value: '', disabled: this.isView }, Validators.maxLength(2000)],
    showInList: [{ value: false, disabled: this.isView }],
    clickAction: [{ value: '', disabled: this.isView }],
    clickTarget: [{ value: '', disabled: this.isView }, Validators.maxLength(200)],
    description: [{ value: '', disabled: this.isView }, Validators.maxLength(1000)],
    status: [{ value: DOC_FIELD_KEY_ACTIVE, disabled: this.isView }],
  });

  ngOnInit(): void {
    this.initFormData();
    this.updateSourceValidators();
    this.form.controls.sourceKind.valueChanges.subscribe(() => {
      this.form.controls.sourceRef.setValue('');
      this.updateSourceValidators();
    });
    this.loadUsedBy();
  }

  private updateSourceValidators(): void {
    this.form.controls.sourceRef.setValidators(this.form.controls.sourceKind.value
      ? [Validators.required, Validators.maxLength(2000)] : [Validators.maxLength(2000)]);
    this.form.controls.sourceRef.updateValueAndValidity({ emitEvent: false });
  }

  private initFormData(): void {
    if ((this.isEdit || this.isView) && this.editData) {
      this.form.patchValue({
        fieldKey: this.editData.fieldKey,
        labelVi: this.editData.labelVi,
        dataType: this.editData.dataType,
        storage: this.editData.storage,
        linkType: this.editData.linkType || '',
        sourceKind: this.editData.sourceKind || '',
        sourceRef: this.editData.sourceRef || '',
        showInList: !!this.editData.showInList,
        clickAction: this.editData.clickAction || '',
        clickTarget: this.editData.clickTarget || '',
        description: this.editData.description || '',
        status: this.editData.status ?? DOC_FIELD_KEY_ACTIVE,
      });
    }
  }

  private loadUsedBy(): void {
    const id = this.editData?.docFieldKeyId;
    if (!id) {
      return;
    }
    this.loadingUsedBy.set(true);
    this.service.getUsedBy(id).subscribe({
      next: (rows: DocFieldKeyUsage[]) => {
        this.usedBy.set(rows);
        this.loadingUsedBy.set(false);
      },
      error: () => this.loadingUsedBy.set(false),
    });
  }

  clickActionRequiresTarget(): boolean {
    const action = this.form.get('clickAction')?.value;
    return !!action && CLICK_ACTIONS_REQUIRE_TARGET.has(action);
  }

  storageRequiresLinkType(): boolean {
    return this.form.get('storage')?.value === STORAGE_REQUIRES_LINK_TYPE;
  }

  // ============================================================
  // DETAIL VIEW (chế độ Xem) — hiển thị Label/Value thuần, không qua control disabled.
  // Đọc thẳng `editData` (nguồn đã patch vào form) để không lệch với logic lấy dữ liệu hiện có.
  // ============================================================

  readonly activeStatusValue = DOC_FIELD_KEY_ACTIVE;

  displayText(value?: string | null): string {
    return (value ?? '').toString().trim() || '—';
  }

  private labelFrom(options: { value: unknown; label: string }[], code?: string | null): string {
    const found = options.find((o) => o.value === (code ?? ''));
    return found ? found.label : this.displayText(code);
  }

  dataTypeLabelOf(code?: string | null): string {
    return this.labelFrom(this.dataTypeOptions, code);
  }

  storageLabelOf(code?: string | null): string {
    return this.labelFrom(this.storageOptions, code);
  }

  linkTypeLabelOf(code?: string | null): string {
    return this.labelFrom(this.linkTypeOptions, code);
  }

  sourceKindLabelOf(code?: string | null): string {
    return this.labelFrom(this.sourceKindOptions, code);
  }

  clickActionLabelOf(code?: string | null): string {
    return this.labelFrom(this.clickActionOptions, code);
  }

  private validate(raw: ReturnType<typeof this.form.getRawValue>): boolean {
    if (raw.sourceKind && (!raw.sourceRef?.trim() || new TextEncoder().encode(raw.sourceRef).length > 2000)) {
      this.toastService.error(this.translate.instant('docFieldKey.validation.sourceRef'));
      return false;
    }
    if (raw.storage === STORAGE_REQUIRES_LINK_TYPE && !raw.linkType) {
      this.toastService.error(this.translate.instant('docFieldKey.validation.storageXrefRequiresLinkType'));
      return false;
    }
    if (raw.clickAction && CLICK_ACTIONS_REQUIRE_TARGET.has(raw.clickAction) && !raw.clickTarget?.trim()) {
      this.toastService.error(this.translate.instant('docFieldKey.validation.clickActionRequiresTarget'));
      return false;
    }
    return true;
  }

  handleSubmit(): void {
    if (this.submitting()) {
      return;
    }
    if (this.isView) {
      this.handleCancel();
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const raw = this.form.getRawValue();
    if (!this.validate(raw)) {
      return;
    }

    const payload: Partial<DocFieldKeyDto> = {
      ...(this.isEdit && this.editData ? { docFieldKeyId: this.editData.docFieldKeyId } : {}),
      fieldKey: (raw.fieldKey || '').trim().toUpperCase().replace(/[^A-Z0-9_]/g, '_'),
      labelVi: (raw.labelVi || '').trim(),
      dataType: raw.dataType as string,
      storage: raw.storage as string,
      linkType: raw.linkType || null,
      sourceKind: raw.sourceKind || null,
      sourceRef: raw.sourceKind && raw.sourceRef ? raw.sourceRef.trim() : null,
      showInList: raw.showInList ? 1 : 0,
      clickAction: raw.clickAction || null,
      clickTarget: raw.clickTarget ? raw.clickTarget.trim() : null,
      description: raw.description ? raw.description.trim() : null,
      status: Number(raw.status ?? DOC_FIELD_KEY_ACTIVE),
    };

    this.submitting.set(true);
    const req = this.isEdit ? this.service.update(payload) : this.service.create(payload);

    req.subscribe({
      next: (result) => {
        this.submitting.set(false);
        this.dialogRef.close(result);
      },
      error: () => {
        this.submitting.set(false);
      },
    });
  }

  handleCancel(): void {
    this.dialogRef.close(false);
  }
}
