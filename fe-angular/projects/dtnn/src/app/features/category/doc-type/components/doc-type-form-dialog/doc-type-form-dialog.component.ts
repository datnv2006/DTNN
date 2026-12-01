import {
   AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  HostListener,
  OnInit,
  inject,
  signal,
  ElementRef,
    ViewChild,
} from '@angular/core';

import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';

import {
  FormArray,
  FormBuilder,
  FormControl,
  AbstractControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';

import { TranslatePipe } from '@ngx-translate/core';

import {
  DynamicDialogConfig,
  DynamicDialogRef,
  DialogService,
} from 'primeng/dynamicdialog';

import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';

import { DocTypeService } from '../../services/doc-type.service';
import { ConfirmExitDialogComponent } from '../confirm-exit-dialog/confirm-exit-dialog.component';

import {
  DocTypeFormDialogData,
  DocTypeRequest,
} from '../../dto/doc-type.dto';

// ============================================================
// NUMBERING RULE TYPES
// ============================================================

type NumberingRuleFormGroup = FormGroup<{
  value: FormControl<string>;
  order: FormControl<number | null>;
  code: FormControl<string>;
}>;

type NumberingRuleOption = {
  label: string;
  value: string;
  code: string;
  id: string;
};

/**
 * Mã chứng từ chỉ gồm chữ không dấu, chữ số và mọi ký tự đặc biệt trên bàn phím
 * (khớp CODE_REGEX ở backend). Dấu cách do sanitizeCode/pattern xử lý riêng.
 */
function docTypeCodeCharsValidator(
  control: AbstractControl,
): ValidationErrors | null {
  const value = String(control.value ?? '');

 return [...value].some((char) => (char.codePointAt(0) ?? 0) > 0x7f)
  ? { codeAccent: true }
  : null;
}

@Component({
  selector: 'cdtnn-doc-type-form-dialog',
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
  providers: [DialogService],
  templateUrl: './doc-type-form-dialog.component.html',
  styleUrl: './doc-type-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocTypeFormDialogComponent implements OnInit,  AfterViewInit {
  // ============================================================
  // DEPENDENCIES
  // ============================================================
@ViewChild('codeInput')
private codeInput?: ElementRef<HTMLInputElement>;
@ViewChild('nameInput')
private nameInput?: ElementRef<HTMLInputElement>;
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(DocTypeService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(DialogService);

  // ============================================================
  // DIALOG DATA
  // ============================================================

  private readonly dialogData = this.dialogConfig.data as
    | DocTypeFormDialogData
    | undefined;

  readonly initialMode = this.dialogData?.mode ?? 'add';

  readonly currentMode = signal<'add' | 'edit' | 'view' | 'copy'>(
    this.initialMode,
  );

  readonly editData = this.dialogData?.editData;

  // ============================================================
  // MODE
  // ============================================================

  readonly isEdit = signal(this.initialMode === 'edit');
  readonly isView = signal(this.initialMode === 'view');
  readonly isCopy = signal(this.initialMode === 'copy');

  // ============================================================
  // UI STATE
  // ============================================================

  readonly submitting = signal(false);
  readonly numberingExpanded = signal(false);
  readonly numberingSubmitAttempted = signal(false);
  readonly loadingNumberingOptions = signal(false);

  private readonly codeDuplicate = signal(false);

  readonly duplicateCodeValue = signal('');

  readonly hasUnsavedChanges = signal(false);

  // ============================================================
  // NUMBERING OPTIONS
  // ============================================================

  private numberingOptionsLoaded = false;
  private numberingOptionsLoading = false;

  readonly numberingRuleOptions = signal<NumberingRuleOption[]>([]);

  // ============================================================
  // STATUS OPTIONS
  // ============================================================

  readonly statusOptions = this.dialogData?.statusOptions ?? [];

  // ============================================================
  // TITLE
  // ============================================================

  get title(): string {
    switch (this.currentMode()) {
      case 'view':
        return 'docType.form.viewTitle';

      case 'edit':
        return 'docType.form.editTitle';

      case 'copy':
        return 'docType.form.copyTitle';

      default:
        return 'docType.form.addTitle';
    }
  }

  get isCodeRequiredError(): boolean {
    if (this.isView()) {
      return false;
    }

    const control = this.form.controls.code;

    return (
      control.hasError('required') &&
      (control.touched || this.numberingSubmitAttempted())
    );
  }

  // ============================================================
  // FORM
  // ============================================================

  readonly form = this.fb.group({
    code: this.fb.nonNullable.control(
      {
        value: '',
        disabled: this.initialMode === 'edit',
      },
      {
        validators: [
          Validators.required,
          Validators.maxLength(50),
          Validators.pattern(/^\S+$/),
          docTypeCodeCharsValidator,
        ],
      },
    ),

    name: this.fb.nonNullable.control('', {
      validators: [
        Validators.required,
        Validators.maxLength(100),
      ],
    }),

    // Lưu đủ value, order và code trên từng dòng.
    numberingRules: this.fb.array<NumberingRuleFormGroup>([]),

    description: this.fb.nonNullable.control('', {
      validators: [Validators.maxLength(500)],
    }),

    status: this.fb.nonNullable.control(1, {
      validators: [Validators.required],
    }),
  });

  // ============================================================
  // INITIAL FORM VALUE
  // ============================================================

  private initialFormValue = '';

  // ============================================================
  // NUMBERING RULES
  // ============================================================

  get numberingRules(): FormArray<NumberingRuleFormGroup> {
    return this.form.controls.numberingRules;
  }

  // ============================================================
  // NUMBERING RULE PREVIEW
  // ============================================================

  get numberingRulePreview(): string {
    const values = this.numberingRules.controls
      .map((control) => {
        const code = control.controls.code.value?.trim();
        const value = control.controls.value.value?.trim();

        return code || value || '';
      })
      .filter((value) => value.length > 0);

    return values.map((value) => `{${value}}`).join('/');
  }

  // ============================================================
  // CODE DUPLICATE
  // ============================================================

  get isCodeDuplicate(): boolean {
    return this.codeDuplicate();
  }

  // ============================================================
  // CHẶN SPACE CHO MÃ CHỨNG TỪ
  // ============================================================

  @HostListener('keydown', ['$event'])
  onKeyDown(event: KeyboardEvent): void {
    const target = event.target as HTMLElement | null;

    if (!target) {
      return;
    }

    const codeInput = target.closest('[formcontrolname="code"]');

    if (!codeInput) {
      return;
    }

    if (
      event.key === ' ' ||
      event.code === 'Space' ||
      event.key === 'Spacebar'
    ) {
      event.preventDefault();
      event.stopPropagation();
    }
  }

  // ============================================================
  // SANITIZE CODE
  // ============================================================

  private sanitizeCode(value: string): string {
    return String(value ?? '').replace(/\s/g, '');
  }

  // ============================================================
  // GET NUMBERING VALUE CONTROL
  // ============================================================

  getNumberingControl(index: number): FormControl<string> {
    return this.numberingRules.at(index).controls.value;
  }

  // ============================================================
  // GET ORDER CONTROL
  // ============================================================

  getOrderControl(index: number): FormControl<number | null> {
    return this.numberingRules.at(index).controls.order;
  }
ngAfterViewInit(): void {
  setTimeout(() => {
    const mode = this.currentMode();

    if (mode === 'add' || mode === 'copy') {
      this.codeInput?.nativeElement.focus();
      return;
    }

    if (mode === 'edit') {
      this.nameInput?.nativeElement.focus();
    }
  });
}
  // ============================================================
  // NUMBERING VALUE INVALID
  // ============================================================

  isNumberingValueInvalid(index: number): boolean {
    if (this.isView() || !this.numberingSubmitAttempted()) {
      return false;
    }

    const control = this.numberingRules.at(index)?.controls.value;

    if (!control) {
      return false;
    }

    return !String(control.value ?? '').trim();
  }

  // ============================================================
  // NUMBERING ORDER INVALID
  // ============================================================

  isNumberingOrderInvalid(_index: number): boolean {
    return false;
  }

  // ============================================================
  // NUMBERING RULE ERROR
  // ============================================================

  get shouldShowNumberingRuleError(): boolean {
    if (this.isView() || !this.numberingSubmitAttempted()) {
      return false;
    }

    if (this.numberingRules.length === 0) {
      return true;
    }

    return this.numberingRules.controls.some((_, index) =>
      this.isNumberingValueInvalid(index),
    );
  }

  // ============================================================
  // NUMBERING RULE INVALID
  // ============================================================

  get isNumberingRuleInvalid(): boolean {
    if (this.numberingRules.length === 0) {
      return true;
    }

    return this.numberingRules.controls.some((_, index) =>
      this.isNumberingValueInvalid(index),
    );
  }

  // ============================================================
  // INIT
  // ============================================================

  ngOnInit(): void {
    this.applyInitialData();

    if (this.initialMode === 'view') {
      this.form.disable();
    }

    if (this.initialMode === 'edit') {
      this.form.enable();
      this.form.controls.code.disable();
    }

    if (this.initialMode === 'copy') {
      this.form.enable();
    }

    this.initialFormValue = JSON.stringify(this.form.getRawValue());

    this.form.controls.code.valueChanges.subscribe((value) => {
      const currentValue = String(value ?? '');
      const sanitizedValue = this.sanitizeCode(currentValue);

      if (currentValue !== sanitizedValue) {
        this.form.controls.code.setValue(sanitizedValue, {
          emitEvent: false,
        });
      }

      if (this.codeDuplicate()) {
        this.clearCodeDuplicateError();
      }
    });

    this.form.valueChanges.subscribe(() => {
      const currentValue = JSON.stringify(this.form.getRawValue());

      this.hasUnsavedChanges.set(
        currentValue !== this.initialFormValue,
      );
    });
  }

  // ============================================================
  // CREATE NUMBERING ROW
  // ============================================================

  private createNumberingRow(
    value = '',
    order: number | null = this.numberingRules.length + 1,
    code = '',
  ): NumberingRuleFormGroup {
    return this.fb.group({
      value: this.fb.nonNullable.control(value, {
        validators: [Validators.required],
      }),

      order: this.fb.control<number | null>(order),

      code: this.fb.nonNullable.control(code),
    });
  }

  // ============================================================
  // ADD NUMBERING COMPONENT
  // ============================================================

  handleAddNumberingComponent(): void {
    if (this.isView()) {
      return;
    }

    this.numberingSubmitAttempted.set(false);
    this.numberingExpanded.set(true);

    this.numberingRules.push(
      this.createNumberingRow('', this.numberingRules.length + 1),
    );

    this.loadApDomains();
  }

  // ============================================================
  // REMOVE NUMBERING COMPONENT
  // ============================================================

  handleRemoveNumberingComponent(index: number): void {
    if (this.isView()) {
      return;
    }

    if (index < 0 || index >= this.numberingRules.length) {
      return;
    }

    this.numberingRules.removeAt(index);
    this.renumberNumberingRules();

    if (this.numberingRules.length === 0) {
      this.numberingExpanded.set(false);
    }
  }

  // ============================================================
  // RE-NUMBER
  // ============================================================

  private renumberNumberingRules(): void {
    this.numberingRules.controls.forEach((control, index) => {
      control.controls.order.setValue(index + 1, {
        emitEvent: false,
      });
    });
  }

  // ============================================================
  // PARSE NUMBERING TEMPLATE
  // ============================================================

  private parseNumberingTemplate(template: string): string[] {
    const aliases: Record<string, string> = {
      Ma: 'MaChungTu',
      MaChungTu: 'MaChungTu',
      So: 'So',
      Nam: 'Nam',
      ChiCuc: 'ChiCuc',
      Phong: 'Phong',
      DiemKho: 'DiemKho',
      Ngan: 'Ngan',
      Lo: 'Lo',
    };

    const tokens = template.match(/\{([^{}]+)\}/g);
    // Excel imports can store component codes separated by commas or slashes
    // (for example: "So,ChiCuc,Lo" or "ChiCuc/DiemKho/Lo"). Saved template
    // strings with braces are parsed as individual tokens above.
    const values = tokens?.length
      ? tokens.map((token) => token.slice(1, -1).trim())
      : template.split(/[,\/]/).map((token) => token.trim());

    return values
      .map((value) => aliases[value] ?? value)
      .filter(Boolean);
  }

  // ============================================================
  // LOAD AP DOMAIN
  // ============================================================
private loadApDomains(onLoaded?: () => void): void {
  if (
    this.numberingOptionsLoaded &&
    this.numberingRuleOptions().length > 0
  ) {
    this.syncNumberingRuleOptions();
    onLoaded?.();
    return;
  }

  if (this.numberingOptionsLoading) {
    return;
  }

  this.numberingOptionsLoading = true;
  this.loadingNumberingOptions.set(true);

  this.service.activeApDomains('NUMBERING_RULE').subscribe({
    next: (response: unknown) => {
      const data = this.extractArray(response);

     
      
const options: NumberingRuleOption[] = data
  .map((item, index) => {
    const rawValue = item['value'];
    const rawCode = item['code'];
    const rawName = item['name'];

    const value =
      typeof rawValue === 'string' || typeof rawValue === 'number'
        ? String(rawValue).trim()
        : '';

    const code =
      typeof rawCode === 'string' || typeof rawCode === 'number'
        ? String(rawCode).trim()
        : '';

    const name =
      typeof rawName === 'string' || typeof rawName === 'number'
        ? String(rawName).trim()
        : '';

    return {
      id: `${code}_${index}`,
      label: name ? `${value} – ${name}` : value,
      value,
      code,
    };
  })
  .filter(
    (item) => item.value !== '' && item.code !== '',
  );



      this.numberingRuleOptions.set(options);

      // Ghép các lựa chọn đã lưu với danh mục vừa tải.
      this.syncNumberingRuleOptions();

      this.numberingOptionsLoaded = true;
      this.numberingOptionsLoading = false;
      this.loadingNumberingOptions.set(false);

      onLoaded?.();
    },

    error: (error: HttpErrorResponse) => {
      console.error(
        'Load NUMBERING_RULE thất bại:',
        error,
      );

      this.numberingOptionsLoading = false;
      this.numberingOptionsLoaded = false;
      this.loadingNumberingOptions.set(false);
    },
  });
}
private syncNumberingRuleOptions(): void {
  const currentOptions = [...this.numberingRuleOptions()];
  const mergedOptions = [...currentOptions];

  this.numberingRules.controls.forEach((control, index) => {
    const value = String(
      control.controls.value.value ?? '',
    ).trim();

    const code = String(
      control.controls.code.value ?? '',
    ).trim();

    if (!value||code) {
      return;
    }

    // Ưu tiên tìm theo code, sau đó tìm theo value.
    let matchedOption = mergedOptions.find(
      (option) => code && option.code === code,
    );

    if (!matchedOption) {
      matchedOption = mergedOptions.find(
        (option) => value && option.value === value,
      );
    }

    if (matchedOption) {
      control.controls.value.setValue(
        matchedOption.value,
        { emitEvent: false },
      );

      control.controls.code.setValue(
        matchedOption.code,
        { emitEvent: false },
      );

      return;
    }

    // Nếu API không trả về lựa chọn cũ, giữ lựa chọn đó
    // để dropdown vẫn có thể hiển thị giá trị đã lưu.
    const preservedValue = value || code;

    mergedOptions.push({
      id: `preserved_${index}_${preservedValue}`,
      label: preservedValue,
      value: preservedValue,
      code: code || preservedValue,
    });

    control.controls.value.setValue(
      preservedValue,
      { emitEvent: false },
    );

    if (!code) {
      control.controls.code.setValue(
        preservedValue,
        { emitEvent: false },
      );
    }
  });

  this.numberingRuleOptions.set(mergedOptions);
}
  // ============================================================
  // NORMALIZE NUMBERING VALUE
  // ============================================================

 
private normalizeNumberingValue(item: unknown): string {
  if (typeof item === 'string' || typeof item === 'number') {
    return String(item).trim();
  }

  if (item && typeof item === 'object' && !Array.isArray(item)) {
    const value = item as Record<string, unknown>;
    const candidates = [
      value['value'],
      value['code'],
      value['maChungTu'],
    ];

    const result = candidates.find(
      (candidate): candidate is string | number =>
        typeof candidate === 'string' || typeof candidate === 'number',
    );

    return result === undefined ? '' : String(result).trim();
  }

  return '';
}


  // ============================================================
  // EXTRACT API ARRAY
  // ============================================================

  private extractArray(response: unknown): Record<string, unknown>[] {
    if (Array.isArray(response)) {
      return response as Record<string, unknown>[];
    }

    if (!response || typeof response !== 'object') {
      return [];
    }

    const object = response as Record<string, unknown>;
    const data = object['data'];

    if (Array.isArray(data)) {
      return data as Record<string, unknown>[];
    }

    if (data && typeof data === 'object') {
      const nestedData = data as Record<string, unknown>;

      if (Array.isArray(nestedData['content'])) {
        return nestedData['content'] as Record<string, unknown>[];
      }

      if (Array.isArray(nestedData['result'])) {
        return nestedData['result'] as Record<string, unknown>[];
      }
    }

    if (Array.isArray(object['content'])) {
      return object['content'] as Record<string, unknown>[];
    }

    if (Array.isArray(object['result'])) {
      return object['result'] as Record<string, unknown>[];
    }

    return [];
  }

  // ============================================================
  // APPLY INITIAL DATA
  // ============================================================

  private applyInitialData(): void {
    const data = this.editData;

    if (!data) {
      this.form.patchValue({
        code: '',
        name: '',
        description: '',
        status: 1,
      });

      this.numberingRules.clear();
      this.numberingExpanded.set(false);
      this.numberingSubmitAttempted.set(false);
      this.clearCodeDuplicateError();

      return;
    }

    this.form.patchValue({
      code: this.initialMode === 'copy' ? '' : data.code ?? '',
      name: data.name ?? '',
      description:
        this.initialMode === 'copy' ? '' : data.description ?? '',
      status: this.initialMode === 'copy' ? 1 : data.status ?? 1,
    });

    this.clearCodeDuplicateError();

    const numberingRule = data.numberingRule;

    if (numberingRule) {
      this.loadInitialNumberingRules(numberingRule);
    } else if (this.initialMode === 'edit') {
      this.numberingExpanded.set(true);

      this.numberingRules.push(this.createNumberingRow('', 1));

      this.loadApDomains();
    }
  }

  // ============================================================
  // LOAD INITIAL NUMBERING RULES
  // ============================================================

  private loadInitialNumberingRules(numberingRule: unknown): void {
    this.numberingRules.clear();

    let values: string[] = [];

    if (Array.isArray(numberingRule)) {
      values = numberingRule
        .map((item) => this.normalizeNumberingValue(item))
        .filter(Boolean);
    } else if (typeof numberingRule === 'string') {
      const template = numberingRule.trim();

      if (!template) {
        return;
      }

      let parsed: unknown;

      try {
        parsed = JSON.parse(template);
      } catch {
        parsed = template;
      }

      if (Array.isArray(parsed)) {
        values = parsed
          .map((item) => this.normalizeNumberingValue(item))
          .filter(Boolean);
      } else if (typeof parsed === 'string') {
        values = this.parseNumberingTemplate(parsed);
      } else if (parsed && typeof parsed === 'object') {
        const value = this.normalizeNumberingValue(parsed);

        if (value) {
          values = [value];
        }
      }
    }

    values.forEach((value, index) => {
      this.numberingRules.push(
        this.createNumberingRow(value, index + 1),
      );
    });

    if (this.numberingRules.length > 0) {
      this.numberingExpanded.set(true);
    }

    this.loadApDomains();
  }

  // ============================================================
  // MARK NUMBERING RULES AS TOUCHED
  // ============================================================

  private markNumberingRulesAsTouched(): void {
    this.numberingRules.markAsTouched();
    this.numberingRules.markAsDirty();

    this.numberingRules.controls.forEach((control) => {
      const numberingControl = control.controls.value;
      const orderControl = control.controls.order;

      numberingControl.markAsTouched();
      numberingControl.markAsDirty();
      numberingControl.updateValueAndValidity();

      orderControl.markAsTouched();
      orderControl.markAsDirty();
      orderControl.updateValueAndValidity();
    });

    this.numberingRules.updateValueAndValidity();
  }

  // ============================================================
  // VIEW -> EDIT
  // ============================================================

  handleEdit(): void {
    if (!(this.isView() && this.editData)) {
      return;
    }

    this.currentMode.set('edit');
    this.isView.set(false);
    this.isEdit.set(true);
    this.isCopy.set(false);

    this.numberingSubmitAttempted.set(false);
    this.clearCodeDuplicateError();

    this.form.enable();

    // Mã chứng từ không được sửa trong chế độ edit.
    this.form.controls.code.disable();

    if (this.numberingRules.length === 0) {
      this.numberingExpanded.set(true);
      this.numberingRules.push(this.createNumberingRow('', 1));
      this.loadApDomains();
    }

    this.form.updateValueAndValidity();
  }

  // ============================================================
  // SUBMIT
  // ============================================================

  handleSubmit(): void {
    if (this.isView()) {
      return;
    }

    this.numberingSubmitAttempted.set(true);

    const codeControl = this.form.controls.code;

    const code = this.sanitizeCode(
      String(codeControl.value ?? '').trim(),
    );

    if (codeControl.value !== code) {
      codeControl.setValue(code, {
        emitEvent: false,
      });
    }

    this.clearCodeDuplicateError();

    if (!code) {
      codeControl.markAsTouched();
      this.form.markAllAsTouched();
      return;
    }

    if (/\s/.test(code)) {
      codeControl.markAsTouched();

     
codeControl.setErrors({
  ...codeControl.errors,
  pattern: true,
});


      return;
    }

    if (this.numberingRules.length === 0) {
      this.form.markAllAsTouched();
      return;
    }

    const hasInvalidNumberingRule =
      this.numberingRules.controls.some((_, index) =>
        this.isNumberingValueInvalid(index),
      );

    if (hasInvalidNumberingRule) {
      this.markNumberingRulesAsTouched();
      return;
    }

    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.numberingSubmitAttempted.set(false);

    const raw = this.form.getRawValue();

    const numberingRules = this.numberingRules.controls.map((control) =>
      String(control.controls.value.value ?? '').trim(),
    );

    const payload: DocTypeRequest = {
      code: this.sanitizeCode(String(raw.code ?? '').trim()),
      name: String(raw.name ?? '').trim(),
      description: String(raw.description ?? '').trim(),
      numberingRule: JSON.stringify(numberingRules),
      status: raw.status ?? 1,
    };

    this.submitting.set(true);

    const request =
      this.isEdit() && this.editData
        ? this.service.update({
            ...payload,
            docTypeId: this.editData.docTypeId,
          })
        : this.service.create(payload);

    request.subscribe({
      next: (result) => {
        this.submitting.set(false);
        this.clearCodeDuplicateError();

        this.initialFormValue = JSON.stringify(
          this.form.getRawValue(),
        );

        this.hasUnsavedChanges.set(false);
        this.dialogRef.close(result);
      },

      error: (error: HttpErrorResponse) => {
        console.error('DOC TYPE SAVE ERROR:', error);

        this.submitting.set(false);

        const detail = String(
          error?.error?.detail ??
            error?.error?.message ??
            error?.error?.error ??
            '',
        ).trim();

        if (this.isDuplicateCodeError(error, detail)) {
          this.showCodeDuplicateError(code);
          return;
        }

        // Các lỗi khác được log; không tạo toast trùng với interceptor.
        console.warn('DOC TYPE SAVE ERROR - TOAST BLOCKED:', error);
      },
    });
  }

  // ============================================================
  // CHECK DUPLICATE ERROR
  // ============================================================

  private isDuplicateCodeError(
    error: HttpErrorResponse,
    detail: string,
  ): boolean {
    const normalizedDetail = String(detail ?? '')
      .toLowerCase()
      .trim();

    if (error?.status === 409) {
      return true;
    }

    return (
      normalizedDetail.includes('đã tồn tại') ||
      normalizedDetail.includes('da ton tai') ||
      normalizedDetail.includes('tồn tại') ||
      normalizedDetail.includes('ton tai') ||
      normalizedDetail.includes('duplicate') ||
      normalizedDetail.includes('already exists') ||
      normalizedDetail.includes('already exist') ||
      normalizedDetail.includes('code.duplicate')
    );
  }

  // ============================================================
  // SHOW DUPLICATE CODE
  // ============================================================

  private showCodeDuplicateError(code: string): void {
    this.codeDuplicate.set(true);
    this.duplicateCodeValue.set(code);

    const codeControl = this.form.controls.code;

    codeControl.markAsTouched();
    codeControl.markAsDirty();

    console.warn(`Mã chứng từ đã tồn tại: ${code}`);
  }

  // ============================================================
  // CLEAR DUPLICATE CODE
  // ============================================================

  private clearCodeDuplicateError(): void {
    this.codeDuplicate.set(false);
    this.duplicateCodeValue.set('');
  }

  // ============================================================
  // CANCEL
  // ============================================================

  handleCancel(): void {
    if (this.isView()) {
      this.dialogRef.close(null);
      return;
    }

    if (!this.hasUnsavedChanges()) {
      this.dialogRef.close(null);
      return;
    }

    const confirmRef = this.dialogService.open(
      ConfirmExitDialogComponent,
      {
        header: '',
        width: '400px',
        modal: true,
        closable: false,
        dismissableMask: false,
      },
    );

    confirmRef?.onClose.subscribe((confirmed: boolean) => {
      if (confirmed) {
        this.dialogRef.close(null);
      }
    });
  }
}
