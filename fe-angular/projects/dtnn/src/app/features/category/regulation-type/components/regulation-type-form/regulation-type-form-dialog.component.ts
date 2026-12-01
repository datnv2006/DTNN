import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  OnInit,
  AfterViewInit,
  ElementRef,
  signal,
  TemplateRef,
  viewChild,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators, FormArray, AbstractControl, ValidatorFn } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  CmmTextareaDirective,
  ToastService,
  ValidationDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import {
  REGULATION_TYPE_MAX_LENGTH,
  REGULATION_TYPE_STATUS,
} from '../../constants/regulation-type.const';
import {
  RegulationTypeDialogMode,
  RegulationTypeFormDialogData,
  RegulationTypeRequest,
} from '../../dto/regulation-type.dto';
import { RegulationTypeService } from '../../services/regulation-type.service';
import { fromApiDate } from '@utils/format-date';

/** Validator: chặn chuỗi toàn dấu cách (tương thích với ValidationDirective của @cdtnn-core/ui) */
const noWhitespaceOnly = (): ValidatorFn => (control: AbstractControl) => {
  const value: string = control.value ?? '';
  if (!value) {
    return null;
  }
  return value.trim().length === 0 ? { whitespace: { value } } : null;
};

/** Cross-field validator: effectiveDate phải >= issuedDate */
const effectiveDateAfterIssuedDate = (): ValidatorFn => (group: AbstractControl) => {
  const issued = group.get('issuedDate')?.value as Date | null;
  const effective = group.get('effectiveDate')?.value as Date | null;
  if (!(issued && effective)) {
    return null;
  }
  return effective < issued ? { effectiveDateBeforeIssuedDate: true } : null;
};

const DIALOG_TITLE_KEYS = {
  add: 'regulationType.form.addTitle',
  edit: 'regulationType.form.editTitle',
  view: 'regulationType.form.viewTitle',
  copy: 'regulationType.form.copyTitle',
} as const;

const toApiDate = (date?: Date | null): string | null => {
  if (!date) {
    return null;
  }
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T00:00:00`;
};

@Component({
  selector: 'dtnn-regulation-type-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CDTNNTableModule,
    CmmButtonComponent,
    CmmDatepickerComponent,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmTextDirective,
    CmmTextareaDirective,
    ValidationDirective,
  ],
  templateUrl: './regulation-type-form-dialog.component.html',
  styleUrl: './regulation-type-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RegulationTypeFormDialogComponent implements OnInit, AfterViewInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(RegulationTypeService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly toastService = inject(ToastService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly el = inject(ElementRef);

  private readonly dialogData = this.dialogConfig.data as RegulationTypeFormDialogData | undefined;
  private readonly initialMode: RegulationTypeDialogMode = this.dialogData?.mode ?? 'add';

  readonly mode = signal<RegulationTypeDialogMode>(this.initialMode);
  readonly editData = this.dialogData?.editData;
  readonly isEdit = computed(() => this.mode() === 'edit');
  readonly isView = computed(() => this.mode() === 'view');
  readonly isAddOrCopy = computed(() => this.mode() === 'add' || this.mode() === 'copy');

  readonly maxLength = REGULATION_TYPE_MAX_LENGTH;
  readonly submitting = signal(false);

  readonly standardTypeOptions = signal<{ label: string; value: string }[]>([]);
  readonly goodsClassNameOptions = signal<{ label: string; value: string }[]>([]);
  readonly issuerCodeOptions = signal<{ label: string; value: string }[]>([]);
  readonly circularIssuerCodeOptions = signal<{ label: string; value: string }[]>([]);

  // Loading states
  readonly loadingStandardType = signal(true);
  readonly loadingGoodsClassName = signal(true);
  readonly loadingIssuerCode = signal(true);
  readonly loadingCircularIssuerCode = signal(false);

  readonly title = computed(() => DIALOG_TITLE_KEYS[this.mode()]);

  readonly isActive = computed(() => this.form.get('status')?.value === REGULATION_TYPE_STATUS.ACTIVE);

  readonly duplicateSymbolMessage = signal<string>('');
  readonly symbolCustomMessages = computed<Record<string, string>>(() => ({
    duplicate: this.duplicateSymbolMessage(),
  }));

  readonly docCodeCustomMessages = computed<Record<string, string>>(() => ({
    pattern: this.translate.instant('regulationType.validation.docCode.pattern'),
  }));

  onDocCodeInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (input?.value) {
      const upper = input.value.toUpperCase();
      if (upper !== input.value) {
        this.form.get('docCode')?.setValue(upper, { emitEvent: false });
      }
    }
  }

  readonly form = this.fb.group(
    {
      docCode: [
        {
          value: '',
          disabled: this.initialMode === 'view' || this.initialMode === 'edit',
        },
        [
          Validators.required,
          noWhitespaceOnly(),
          Validators.maxLength(REGULATION_TYPE_MAX_LENGTH.docCode),
          Validators.pattern(/^[A-Z0-9_-]+$/),
        ],
      ],
      standardType: [{ value: null as string | null, disabled: this.initialMode === 'view' }, Validators.required],
      symbol: [
        { value: '', disabled: this.initialMode === 'view' },
        [Validators.required, noWhitespaceOnly(), Validators.maxLength(REGULATION_TYPE_MAX_LENGTH.symbol)],
      ],
      docName: [
        { value: '', disabled: this.initialMode === 'view' },
        [Validators.required, noWhitespaceOnly(), Validators.maxLength(REGULATION_TYPE_MAX_LENGTH.docName)],
      ],
      goodClassName: [{ value: null as string | null, disabled: this.initialMode === 'view' }],
      issuerCode: [{ value: null as string | null, disabled: this.initialMode === 'view' }, Validators.required],
      issuedDate: [{ value: null as Date | null, disabled: this.initialMode === 'view' }, Validators.required],
      effectiveDate: [{ value: null as Date | null, disabled: this.initialMode === 'view' }, Validators.required],
      // Khung thông tin thông tư (3 trường tự nhập không bắt buộc)
      circularNo: [
        { value: '', disabled: this.initialMode === 'view' },
        [noWhitespaceOnly(), Validators.maxLength(REGULATION_TYPE_MAX_LENGTH.circularNo)],
      ],
      circularEffectiveDate: [{ value: null as Date | null, disabled: this.initialMode === 'view' }],
      circularIssuerCode: [{ value: null as string | null, disabled: this.initialMode === 'view' }],
      status: [{ value: REGULATION_TYPE_STATUS.ACTIVE as number | null, disabled: true }, Validators.required],
      note: [
        { value: '', disabled: this.initialMode === 'view' },
        [noWhitespaceOnly(), Validators.maxLength(REGULATION_TYPE_MAX_LENGTH.note)],
      ],
      standardTypeOther: [
        { value: '', disabled: this.initialMode === 'view' },
        [Validators.maxLength(REGULATION_TYPE_MAX_LENGTH.standardTypeOther)],
      ],
      documentLinks: this.fb.array([]),
    },
    { validators: effectiveDateAfterIssuedDate() },
  );

  get documentLinks(): FormArray {
    return (this.form.get('documentLinks') as FormArray) || new FormArray([]);
  }

  readonly docActionCol = viewChild<TemplateRef<unknown>>('docActionCol');
  readonly docOrderCol = viewChild<TemplateRef<unknown>>('docOrderCol');
  readonly docContentCol = viewChild<TemplateRef<unknown>>('docContentCol');
  readonly docFileCol = viewChild<TemplateRef<unknown>>('docFileCol');

  readonly documentRows = signal<AbstractControl[]>([]);

  readonly documentColumns = computed<ColumnDefinition[][]>(() => {
    const columns: ColumnDefinition[] = [];
    if (!this.isView()) {
      columns.push({
        header: 'regulationType.field.action',
        field: '',
        width: '4.5rem',
        tdClassName: 'text-center',
        thClassName: 'text-center',
        customTemplate: this.docActionCol(),
      });
    }
    columns.push(
      {
        header: 'regulationType.field.ordinalNumber',
        field: '',
        width: '3.5rem',
        tdClassName: 'text-center',
        thClassName: 'text-center',
        customTemplate: this.docOrderCol(),
      },
      {
        header: 'regulationType.field.content',
        field: 'content',
        width: '41%',
        customTemplate: this.docContentCol(),
      },
      {
        header: 'regulationType.field.fileName',
        field: 'fileName',
        customTemplate: this.docFileCol(),
      },
    );
    return [columns.map((c, i) => ({ ...c, index: i + 1 }))];
  });

  private syncDocumentRows(): void {
    this.documentRows.set([...this.documentLinks.controls]);
  }

  indexOfRow(row: AbstractControl): number {
    return this.documentRows().indexOf(row);
  }

  formatFileSize(bytes?: number | null): string {
    if (bytes === null || bytes === undefined || Number.isNaN(bytes)) {
      return '';
    }
    if (bytes < 1024) {
      return `${bytes} B`;
    }
    if (bytes < 1024 * 1024) {
      return `${Math.ceil(bytes / 1024)} KB`;
    }
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  addDocumentRow(): void {
    this.documentLinks.push(
      this.fb.group({
        linkId: [null],
        documentId: [null],
        content: [{ value: '', disabled: this.isView() }],
        fileName: [{ value: '', disabled: this.isView() }],
        fileSize: [null],
        _file: [null],
      }),
    );
    this.syncDocumentRows();
  }

  removeDocumentRow(index: number): void {
    this.documentLinks.removeAt(index);
    this.syncDocumentRows();
    this.form.markAsDirty();
  }

  handleFileUpload(index: number): void {
    const fileInput = document.getElementById(`fileInput_${index}`) as HTMLInputElement;
    if (fileInput) {
      fileInput.click();
    }
  }

  onFileSelected(event: Event, index: number): void {
    const input = event.target as HTMLInputElement;
    if (!input.files || input.files.length === 0) {
      return;
    }

    const file = input.files[0];

    // Chặn file rỗng (0 byte)
    if (file.size === 0) {
      this.toastService.error(
        this.translate.instant('common.error'),
        this.translate.instant('regulationType.message.attachmentFileEmpty', {
          fileName: file.name,
        }) || `Tệp "${file.name}" rỗng (0 byte), vui lòng chọn tệp khác.`,
      );
      input.value = '';
      return;
    }

    // Ràng buộc dung lượng tối đa 20MB
    const MAX_SIZE = 20 * 1024 * 1024;
    if (file.size > MAX_SIZE) {
      this.toastService.error(
        this.translate.instant('common.error'),
        this.translate.instant('regulationType.message.attachmentMaxSize', {
          fileName: file.name,
          maxSize: 20,
        }) || `Dung lượng file "${file.name}" vượt quá 20MB. Vui lòng chọn file khác.`,
      );
      input.value = '';
      return;
    }

    // Khi chọn file (dù là thêm dòng mới hay thay file ở dòng đã có):
    // Đặt documentId = null, linkId = null để BE tạo Document mới từ file này và thay thế link cũ
    this.documentLinks.at(index).patchValue({
      linkId: null,
      documentId: null,
      fileName: file.name,
      fileSize: file.size,
      _file: file,
    });
    this.form.markAsDirty();

    // Reset input để chọn lại cùng file vẫn trigger change event
    input.value = '';
  }

  /**
   * Tải file đính kèm:
   * - Nếu file mới được upload từ client (_file) -> Tải từ blob local
   * - Nếu file đã được lưu trong DB (documentId) -> Tải qua API backend
   */
  downloadAttachment(index: number): void {
    const row = this.documentLinks.at(index);
    if (!row) {
      return;
    }
    const fileName = row.get('fileName')?.value || 'attachment';
    const file = row.get('_file')?.value as File | null;
    const documentId = row.get('documentId')?.value as number | null;

    if (file) {
      const url = window.URL.createObjectURL(file);
      const link = document.createElement('a');
      link.href = url;
      link.download = fileName;
      link.click();
      window.URL.revokeObjectURL(url);
      return;
    }

    if (documentId) {
      this.service.downloadAttachment(documentId).subscribe({
        next: (blob) => {
          const url = window.URL.createObjectURL(blob);
          const link = document.createElement('a');
          link.href = url;
          link.download = fileName;
          link.click();
          window.URL.revokeObjectURL(url);
        },
        error: () => {
          this.toastService.error(
            this.translate.instant('common.error'),
            this.translate.instant('regulationType.message.downloadFailed'),
          );
        },
      });
    }
  }

  ngOnInit(): void {
    this.setupStandardTypeListener();
    this.applyInitialData();
    this.syncDocumentRows();
    this.updateStandardTypeOtherValidators(this.form.get('standardType')?.value);
    this.loadDropdownOptions();
    this.setupSymbolChangeListener();
    this.setupDocCodeChangeListener();
  }

  ngAfterViewInit(): void {
    if (!this.isView()) {
      // Thêm mới/Sao chép: focus vào Mã tài liệu (#docCode).
      // Cập nhật: focus vào trường nhập đầu tiên không khóa -> Loại tài liệu (#standardType).
      setTimeout(() => {
        const targetSelector = this.isEdit() ? '#standardType' : '#docCode';
        let target = this.el.nativeElement.querySelector(targetSelector) as HTMLElement | null;
        if (!target && this.isEdit()) {
          target = this.el.nativeElement.querySelector('[formcontrolname="standardType"]') as HTMLElement | null;
        }

        if (target) {
          const focusable = target.matches('input, textarea, select, button, [tabindex="0"], [role="combobox"]')
            ? target
            : target.querySelector<HTMLElement>(
                'input, textarea, select, button, [tabindex="0"], [role="combobox"], .p-select',
              );
          (focusable ?? target).focus();
        } else {
          const fallback = this.el.nativeElement.querySelector(
            'input:not([disabled]):not([readonly]), [tabindex="0"]:not([disabled]), .p-select:not(.p-disabled)',
          ) as HTMLElement | null;
          fallback?.focus();
        }
      }, 150);
    }
  }

  private updateStandardTypeOtherValidators(value?: string | null): void {
    const otherCtrl = this.form.get('standardTypeOther');
    if (!otherCtrl) {
      return;
    }

    if (value === 'OTHER') {
      otherCtrl.setValidators([
        Validators.required,
        noWhitespaceOnly(),
        Validators.maxLength(REGULATION_TYPE_MAX_LENGTH.standardTypeOther),
      ]);
    } else {
      otherCtrl.clearValidators();
      otherCtrl.setValidators([Validators.maxLength(REGULATION_TYPE_MAX_LENGTH.standardTypeOther)]);
    }
    otherCtrl.updateValueAndValidity();
  }

  private setupStandardTypeListener(): void {
    const standardTypeCtrl = this.form.get('standardType');
    const otherCtrl = this.form.get('standardTypeOther');

    if (!(standardTypeCtrl && otherCtrl)) {
      return;
    }

    // Lắng nghe sự thay đổi của Loại tài liệu
    standardTypeCtrl.valueChanges.subscribe((value) => {
      if (value !== 'OTHER') {
        otherCtrl.setValue('');
      }
      this.updateStandardTypeOtherValidators(value);
    });
  }

  /** Load tất cả dropdown options */
  private loadDropdownOptions(): void {
    this.loadStandardTypeOptions();
    this.loadGoodsClassNameOptions();
    this.loadIssuerCodeOptions();
    this.loadCircularIssuerCodeOptions();
  }

  /** Load loại tiêu chuẩn từ StandardType enum */
  private loadStandardTypeOptions(): void {
    this.loadingStandardType.set(true);
    this.service.getStandardTypes().subscribe({
      next: (types) => {
        const options = types.map((type) => ({
          label: type.name, // "QCVN", "TCVN", "Luật", "Nghị định", ...
          value: type.code, // "QCVN", "TCVN", "LUAT", "NGHI_DINH", ...
        }));
        this.standardTypeOptions.set(options);
        this.loadingStandardType.set(false);
      },
      error: () => {
        // Fallback nếu API lỗi
        this.standardTypeOptions.set([]);
        this.loadingStandardType.set(false);
      },
    });
  }

  private loadGoodsClassNameOptions(): void {
    this.loadingGoodsClassName.set(true);
    this.service.getActiveGoodsClassNames().subscribe({
      next: (names) => {
        const goodsOptions = names.map((name) => ({ label: name, value: name }));
        this.goodsClassNameOptions.set(goodsOptions);
        this.loadingGoodsClassName.set(false);
      },
      error: () => {
        this.goodsClassNameOptions.set([]);
        this.loadingGoodsClassName.set(false);
      },
    });
  }

  private withSavedOption(
    options: { label: string; value: string }[],
    savedCode?: string | null,
    savedName?: string | null,
  ): { label: string; value: string }[] {
    if (!savedCode || options.some((opt) => opt.value === savedCode)) {
      return options;
    }
    const rawName = (savedName ?? '').trim() || savedCode;
    const inactiveSuffix = ` (${this.translate.instant('common.inactive') || 'Hết hiệu lực'})`;
    const label = rawName.includes(inactiveSuffix.trim()) ? rawName : `${rawName}${inactiveSuffix}`;
    return [{ label, value: savedCode }, ...options];
  }

  /** Load cơ quan ban hành từ AP_DOMAIN TYPE='MINISTRY' */
  private loadIssuerCodeOptions(): void {
    this.loadingIssuerCode.set(true);
    this.service.getByTypeActive('MINISTRY').subscribe({
      next: (rows) => {
        const options = (rows ?? []).map((row) => ({
          label: row.name, // Hiển thị: "Bộ Tài chính"
          value: row.code, // Lưu vào DB: "BTC"
        }));
        this.resolveSavedIssuerCodeOption(options);
      },
      error: () => {
        this.resolveSavedIssuerCodeOption([]);
      },
    });
  }

  private resolveSavedIssuerCodeOption(options: { label: string; value: string }[]): void {
    const savedCode = this.editData?.issuerCode;
    const savedName = this.editData?.issuerName;
    if (!savedCode || options.some((opt) => opt.value === savedCode)) {
      this.issuerCodeOptions.set(options);
      this.loadingIssuerCode.set(false);
      return;
    }

    if (savedName) {
      this.issuerCodeOptions.set(this.withSavedOption(options, savedCode, savedName));
      this.loadingIssuerCode.set(false);
      return;
    }

    // Fallback: nếu chưa có issuerName từ backend, gọi API lấy mục hết hiệu lực để lấy đúng tên hiển thị
    this.service.getByTypeAndStatus('MINISTRY', 0).subscribe({
      next: (inactiveRows) => {
        const found = inactiveRows?.find((r) => r.code === savedCode);
        const name = found?.name || savedCode;
        this.issuerCodeOptions.set(this.withSavedOption(options, savedCode, name));
        this.loadingIssuerCode.set(false);
      },
      error: () => {
        this.issuerCodeOptions.set(this.withSavedOption(options, savedCode, savedCode));
        this.loadingIssuerCode.set(false);
      },
    });
  }

  /** Load đơn vị ban hành thông tư từ AP_DOMAIN (TYPE='ISSUINGBODY') */
  private loadCircularIssuerCodeOptions(): void {
    this.loadingCircularIssuerCode.set(true);
    this.service.getByTypeActive('ISSUINGBODY').subscribe({
      next: (rows) => {
        const options = (rows ?? []).map((row) => ({
          label: row.name,
          value: row.code,
        }));
        this.resolveSavedCircularIssuerOption(options);
      },
      error: () => {
        this.resolveSavedCircularIssuerOption([]);
      },
    });
  }

  private resolveSavedCircularIssuerOption(options: { label: string; value: string }[]): void {
    const savedCode = this.editData?.circularIssuerCode ?? this.editData?.donViBanHanh;
    const savedName = this.editData?.circularIssuerName;
    if (!savedCode || options.some((opt) => opt.value === savedCode)) {
      this.circularIssuerCodeOptions.set(options);
      this.loadingCircularIssuerCode.set(false);
      return;
    }

    if (savedName) {
      this.circularIssuerCodeOptions.set(this.withSavedOption(options, savedCode, savedName));
      this.loadingCircularIssuerCode.set(false);
      return;
    }

    // Fallback: nếu chưa có circularIssuerName từ backend, gọi API lấy mục hết hiệu lực để lấy đúng tên hiển thị
    this.service.getByTypeAndStatus('ISSUINGBODY', 0).subscribe({
      next: (inactiveRows) => {
        const found = inactiveRows?.find((r) => r.code === savedCode);
        const name = found?.name || savedCode;
        this.circularIssuerCodeOptions.set(this.withSavedOption(options, savedCode, name));
        this.loadingCircularIssuerCode.set(false);
      },
      error: () => {
        this.circularIssuerCodeOptions.set(this.withSavedOption(options, savedCode, savedCode));
        this.loadingCircularIssuerCode.set(false);
      },
    });
  }

  /** Apply dữ liệu ban đầu khi Edit/View/Copy */
  private applyInitialData(): void {
    const editData = this.editData;
    if (!editData) {
      return;
    }
    const isCopy = this.mode() === 'copy';
    this.form.patchValue({
      docCode: isCopy ? '' : editData.docCode,
      standardType: editData.standardType,
      symbol: editData.symbol,
      docName: editData.docName,
      goodClassName: editData.goodClassName ?? '',
      issuerCode: editData.issuerCode,
      issuedDate: editData.issuedDate ? fromApiDate(editData.issuedDate) : null,
      effectiveDate: editData.effectiveDate ? fromApiDate(editData.effectiveDate) : null,
      circularNo: editData.circularNo ?? editData.soThongTu ?? '',
      circularEffectiveDate:
        editData.circularEffectiveDate || editData.ngayHieuLucTT
          ? fromApiDate(editData.circularEffectiveDate || editData.ngayHieuLucTT)
          : null,
      circularIssuerCode: editData.circularIssuerCode ?? editData.donViBanHanh ?? null,
      status: isCopy ? REGULATION_TYPE_STATUS.ACTIVE : editData.status,
      note: editData.note ?? '',
      standardTypeOther: editData.standardTypeOther ?? '',
    });

    if (isCopy) {
      this.form.controls.docCode.enable({ emitEvent: false });
    } else {
      this.form.controls.docCode.disable({ emitEvent: false });
    }

    if (editData.documentLinks?.length) {
      editData.documentLinks.forEach((doc) => {
        this.documentLinks.push(
          this.fb.group({
            linkId: [isCopy ? null : doc.linkId],
            documentId: [doc.documentId],
            content: [{ value: doc.content ?? '', disabled: this.isView() }],
            fileName: [{ value: doc.fileName ?? '', disabled: this.isView() }],
            fileSize: [doc.fileSize ?? null],
            _file: [null], // Không có file mới cho dòng đã tồn tại
          }),
        );
      });
      this.syncDocumentRows();
    }
  }

  /** Chuyển từ View sang Edit mode */
  handleSwitchToEdit(): void {
    this.mode.set('edit');
    this.applyModeToForm();
    this.syncDocumentRows();
  }

  handleRequestDelete(): void {
    this.dialogRef.close({ deleteRequested: true });
  }

  private applyModeToForm(): void {
    const mode = this.mode();
    const controls = this.form.controls;
    const isView = mode === 'view';

    Object.keys(controls).forEach((key) => {
      const control = controls[key as keyof typeof controls];

      if (key === 'status') {
        control.disable({ emitEvent: false });
        return;
      }

      if (key === 'docCode') {
        if (mode === 'add' || mode === 'copy') {
          control.enable({ emitEvent: false });
        } else {
          control.disable({ emitEvent: false });
        }
        return;
      }

      if (isView) {
        control.disable({ emitEvent: false });
      } else {
        control.enable({ emitEvent: false });
      }
    });
  }

  /** Submit form */
  handleSubmit(): void {
    if (this.isView()) {
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      // Đưa con trỏ về trường lỗi đầu tiên
      setTimeout(() => {
        const firstInvalid = this.el.nativeElement.querySelector(
          '.ng-invalid input:not([disabled]), .ng-invalid .p-select:not(.p-disabled), .ng-invalid textarea:not([disabled])',
        ) as HTMLElement | null;
        firstInvalid?.focus();
        firstInvalid?.scrollIntoView({ behavior: 'smooth', block: 'center' });
      }, 0);
      return;
    }

    // Validate các dòng tài liệu đính kèm: dòng nào chưa có file thì báo lỗi và không cho lưu
    const docRows = this.documentLinks.controls;
    for (let i = 0; i < docRows.length; i++) {
      const row = docRows[i];
      const hasFile = !!row.get('documentId')?.value || !!row.get('_file')?.value;
      const fileName = (row.get('fileName')?.value || '').trim();
      if (!hasFile || !fileName) {
        this.toastService.error(
          this.translate.instant('common.error'),
          this.translate.instant('regulationType.message.attachmentFileRequired', { row: i + 1 }) ||
            `Dòng tài liệu đính kèm thứ ${i + 1} chưa chọn file`,
        );
        return;
      }
    }

    const raw = this.form.getRawValue();
    const docCodeInput = (raw.docCode ?? '').trim();

    // Kiểm tra trùng mã tài liệu trước khi gọi API lưu (đối với Thêm mới / Sao chép)
    if (this.isAddOrCopy() && docCodeInput) {
      this.submitting.set(true);
      this.service.search({ keyword: docCodeInput, page: 1, pageSize: 20 }).subscribe({
        next: (res) => {
          const items = res?.content ?? [];
          const isDup = items.some((item) => (item.docCode ?? '').trim().toLowerCase() === docCodeInput.toLowerCase());
          if (isDup) {
            this.submitting.set(false);
            this.handleDuplicateDocCode(docCodeInput);
            return;
          }
          this.executeSave(raw);
        },
        error: () => {
          // Nếu pre-check search lỗi, tiếp tục executeSave để backend kiểm tra
          this.executeSave(raw);
        },
      });
      return;
    }

    this.executeSave(raw);
  }

  private executeSave(raw: any): void {
    const rawLinks = (raw.documentLinks as any[]) || [];
    // Lọc các dòng hợp lệ có file
    const validLinks = rawLinks.filter((link: any) => !!link.documentId || !!link._file);

    const documentLinksData = validLinks.map((link: any) => ({
      linkId: link.linkId,
      documentId: link.documentId,
      content: link.content || '',
      fileName: link.fileName || '',
      fileSize: link.fileSize,
    }));

    const payload: RegulationTypeRequest = {
      docCode: (raw.docCode ?? '').trim().toUpperCase(),
      standardType: raw.standardType ?? '',
      standardTypeOther: raw.standardType === 'OTHER' ? (raw.standardTypeOther ?? '').trim() : undefined,
      symbol: (raw.symbol ?? '').trim(),
      docName: (raw.docName ?? '').trim(),
      goodClassName: raw.goodClassName ?? '',
      issuerCode: raw.issuerCode ?? '',
      issuedDate: toApiDate(raw.issuedDate as Date | null),
      effectiveDate: toApiDate(raw.effectiveDate as Date | null),
      circularNo: (raw.circularNo ?? '').trim() || undefined,
      circularEffectiveDate: toApiDate(raw.circularEffectiveDate as Date | null),
      circularIssuerCode: raw.circularIssuerCode || undefined,
      status: raw.status ?? REGULATION_TYPE_STATUS.ACTIVE,
      note: raw.note ?? undefined,
      documentLinks: documentLinksData,
    };

    const filesToUpload: File[] = [];
    validLinks.forEach((link: any) => {
      if (!link.documentId && link._file) {
        filesToUpload.push(link._file);
      }
    });

    const uploadFiles = filesToUpload.length > 0 ? filesToUpload : undefined;
    this.submitting.set(true);
    const request =
      this.isEdit() && this.editData
        ? this.service.update({ ...payload, id: this.editData.id }, uploadFiles)
        : this.service.create(payload, uploadFiles);

    request.subscribe({
      next: (record) => {
        this.submitting.set(false);
        this.dialogRef.close({ record, savedMode: this.mode() });
      },
      error: (err) => {
        this.submitting.set(false);
        if (this.isDuplicateDocCodeError(err)) {
          this.handleDuplicateDocCode(payload.docCode);
          return;
        }
        if (this.isDuplicateSymbolError(err)) {
          this.showDuplicateSymbolError(payload.symbol);
          return;
        }
        const fallbackKey = this.isEdit() ? 'common.updateFailed' : 'common.createFailed';
        const body = (err as { error?: any })?.error;
        let errorDetail = '';
        if (typeof body === 'string') {
          errorDetail = body;
        } else if (body) {
          if (Array.isArray(body.errors) && body.errors.length > 0) {
            errorDetail = body.errors.map((e: any) => e.message || e.field).filter(Boolean).join('; ');
          }
          if (!errorDetail) {
            errorDetail = body.detail || body.message || body.error || '';
          }
        }
        if (!errorDetail && (err as any)?.message) {
          errorDetail = (err as any).message;
        }
        this.toastService.error(this.translate.instant(fallbackKey), errorDetail, {
          sticky: true,
        });
      },
    });
  }

  private setupDocCodeChangeListener(): void {
    this.form.controls.docCode.valueChanges.subscribe((val) => {
      if (typeof val === 'string') {
        const upper = val.toUpperCase();
        if (upper !== val) {
          this.form.controls.docCode.setValue(upper, { emitEvent: false });
        }
      }
    });
  }

  private isDuplicateDocCodeError(err: any): boolean {
    const body = err?.error;
    const msg = (
      typeof body === 'string' ? body : body?.error || body?.message || body?.detail || err?.message || ''
    ).toLowerCase();
    return (
      (msg.includes('doccode') ||
        msg.includes('mã tài liệu') ||
        msg.includes('ma tai lieu') ||
        msg.includes('mã đã tồn tại') ||
        msg.includes('mã')) &&
      (msg.includes('already exists') ||
        msg.includes('already exist') ||
        msg.includes('đã tồn tại') ||
        msg.includes('da ton tai') ||
        msg.includes('duplicate'))
    );
  }

  private handleDuplicateDocCode(docCode: string): void {
    const message = this.translate.instant('regulationType.message.docCodeDuplicatePopup', { code: docCode });
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('common.notification'),
        description: message,
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnConfirmLabel: 'common.close',
        submitHandler: (ref: DynamicDialogRef) => {
          ref.close(true);
          this.focusDocCodeField();
        },
        closeHandler: (ref: DynamicDialogRef) => {
          ref.close(false);
          this.focusDocCodeField();
        },
      })
      .subscribe();
  }

  private focusDocCodeField(): void {
    setTimeout(() => {
      const input = this.el.nativeElement.querySelector('#docCode') as HTMLElement | null;
      input?.focus();
      input?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }, 0);
  }

  private setupSymbolChangeListener(): void {
    this.form.controls.symbol.valueChanges.subscribe(() => {
      if (this.duplicateSymbolMessage() || this.form.controls.symbol.hasError('duplicate')) {
        this.duplicateSymbolMessage.set('');
        if (this.form.controls.symbol.hasError('duplicate')) {
          const errors = { ...this.form.controls.symbol.errors };
          delete errors['duplicate'];
          this.form.controls.symbol.setErrors(Object.keys(errors).length > 0 ? errors : null);
        }
      }
    });
  }

  private isDuplicateSymbolError(err: any): boolean {
    const body = err?.error;
    const msg = (
      typeof body === 'string' ? body : body?.error || body?.message || body?.detail || err?.message || ''
    ).toLowerCase();
    return (
      (msg.includes('symbol') || msg.includes('ký hiệu') || msg.includes('ky hieu')) &&
      (msg.includes('already exists') ||
        msg.includes('already exist') ||
        msg.includes('đã tồn tại') ||
        msg.includes('da ton tai') ||
        msg.includes('duplicate'))
    );
  }

  private showDuplicateSymbolError(symbol: string): void {
    const message = this.translate.instant('regulationType.message.symbolDuplicate', { symbol });
    this.duplicateSymbolMessage.set(message);

    const symbolControl = this.form.controls.symbol;
    symbolControl.setErrors({ duplicate: true });
    symbolControl.markAsTouched();
    symbolControl.markAsDirty();

    setTimeout(() => {
      const input = this.el.nativeElement.querySelector('#symbol') as HTMLElement | null;
      input?.focus();
      input?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }, 0);
  }

  /** Đóng dialog */
  handleCancel(): void {
    if (this.isView() || !this.form.dirty) {
      this.dialogRef.close(null);
      return;
    }

    // Confirm exit dialog (dirty check)
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('regulationType.message.exitConfirmTitle'),
        description: this.translate.instant('regulationType.message.exitConfirmDesc'),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'common.back',
        btnConfirmLabel: 'common.exit',
        submitHandler: (ref: DynamicDialogRef) => {
          ref.close(true);
          this.dialogRef.close(null);
        },
        closeHandler: (ref: DynamicDialogRef) => ref.close(false),
      })
      .subscribe();
  }
}
