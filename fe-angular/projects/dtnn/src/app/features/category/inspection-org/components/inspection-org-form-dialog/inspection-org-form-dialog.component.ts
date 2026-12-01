import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  OnInit,
  signal,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormArray, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CdtnnUploadTextPipe,
  CmmAutoFocusDirective,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmDividerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmMultiselectComponent,
  CmmSelectComponent,
  CmmTextareaDirective,
  CmmTextDirective,
  ColumnDefinition,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  MultiselectProps,
  ToastService,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  ALLOWED_ATTACHMENT_ACCEPT,
  ALLOWED_ATTACHMENT_LABEL,
  ATTACHMENT_MAX_FILES,
  ATTACHMENT_MAX_SIZE_MB,
  isAllowedAttachment,
} from '@utils/attachment-file-type';
import { fromApiDate, toApiDate } from '@utils/format-date';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { catchError, finalize, forkJoin, map, of } from 'rxjs';
import { ApDomainService } from '../../../ap-domain/services/ap-domain.service';
import {
  INSPECTION_ORG_AP_DOMAIN,
  INSPECTION_ORG_MAX_LENGTH,
  INSPECTION_ORG_OTHER_TYPE_CODE,
  INSPECTION_ORG_PATTERN,
} from '../../constants/inspection-org.const';
import {
  AttachmentDto,
  InspectionOrgDialogMode,
  InspectionOrgDto,
  InspectionOrgOption,
  ProvinceOption,
  WardOption,
} from '../../dto/inspection-org.dto';
import { InspectionOrgService, UploadedFile } from '../../services/inspection-org.service';
import {
  toCodeOptions,
  toProvinceOptions,
  toWardOptions,
  wardsOfProvince,
} from '../../utils/inspection-org-address.util';

/** Không cho nhập chuỗi chỉ toàn ký tự trắng (STT 32). */
const requiredNoWhitespace = (control: AbstractControl): ValidationErrors | null =>
  (control.value ?? '').toString().trim().length === 0 ? { required: true } : null;

/** Multiselect: mảng rỗng = chưa chọn. */
const requiredNonEmptyArray = (control: AbstractControl): ValidationErrors | null =>
  Array.isArray(control.value) && control.value.length > 0 ? null : { required: true };

/** Ô không bắt buộc nhưng nếu có giá trị thì phải khớp mẫu; chỉ toàn khoảng trắng coi như để trống. */
const optionalPattern =
  (pattern: RegExp) =>
  (control: AbstractControl): ValidationErrors | null => {
    const value = (control.value ?? '').toString().trim();
    return value === '' || pattern.test(value) ? null : { pattern: true };
  };

/** Ngày hết hiệu lực không được trước Ngày hiệu lực (cùng ngày vẫn hợp lệ). */
const expiryNotBeforeEffective = (control: AbstractControl): ValidationErrors | null => {
  const expiry = control.value as Date | null;
  const effective = control.parent?.get('registrationEffectiveDate')?.value as Date | null;
  return expiry && effective && expiry.getTime() < effective.getTime() ? { dateOrder: true } : null;
};

@Component({
  selector: 'cdtnn-inspection-org-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    CmmMultiselectComponent,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmDividerComponent,
    CDTNNTableModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmTextareaDirective,
    CmmButtonComponent,
    CmmTextDirective,
    CmmAutoFocusDirective,
    ValidationDirective,
    CdtnnUploadTextPipe,
  ],
  templateUrl: './inspection-org-form-dialog.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class InspectionOrgFormDialogComponent implements OnInit {
  readonly dialogRef = inject(DynamicDialogRef);
  private readonly config = inject(DynamicDialogConfig);
  private readonly service = inject(InspectionOrgService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly fb = inject(FormBuilder);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);

  readonly maxLength = INSPECTION_ORG_MAX_LENGTH;

  readonly mode: InspectionOrgDialogMode = this.config.data?.mode || 'create';
  readonly editData?: InspectionOrgDto = this.config.data?.editData;

  readonly submitting = signal(false);

  /** Form đã khác trạng thái lúc mở chưa — nút Lưu chỉ bật khi có thay đổi (sửa rồi trả về như cũ thì tắt lại). */
  readonly changed = signal(false);
  private initialSnapshot = '';

  // ── danh mục (nhận từ màn danh sách; thiếu thì tự nạp lại, xem reloadMissingOptions) ──
  readonly orgTypeOptions = signal<InspectionOrgOption[]>(this.config.data?.orgTypeOptions ?? []);
  readonly provinceOptions = signal<ProvinceOption[]>(this.config.data?.provinceOptions ?? []);
  readonly allWardOptions = signal<WardOption[]>(this.config.data?.wardOptions ?? []);

  /** Tỉnh đang chọn trong form — nguồn để lọc Phường/Xã. */
  private readonly selectedProvince = signal<string | null>(null);
  /** Loại tổ chức đang chọn — nguồn để hiện/ẩn ô "Loại tổ chức (khác)". */
  private readonly selectedOrgTypes = signal<string[]>([]);

  readonly isView = this.mode === 'view';
  readonly isEdit = this.mode === 'edit';

  readonly showOrgTypeOther = computed(() => this.selectedOrgTypes().includes(INSPECTION_ORG_OTHER_TYPE_CODE));

  readonly orgTypeSelectProps = computed<MultiselectProps>(() => ({
    options: this.orgTypeOptions(),
    optionLabel: 'label',
    optionValue: 'value',
    filter: true,
    placeholder: this.translate.instant('inspectionOrg.placeholder.orgType'),
    showToggleAll: false,
    maxSelectedLabels: 99,
    display: 'comma',
    // Panel gắn vào <body>: không bị khung cuộn của dialog cắt khi mở ở hàng thấp.
    appendTo: 'body',
    // `MultiselectProps` không có `fluid` như `cmm-select`: không đặt thì ô thật `.p-multiselect` chỉ rộng theo nội dung
    // (đo: 282px trong khi ô nhập/ô chọn cùng hàng rộng 757px) dù host `cmm-multiselect` đã rộng đủ.
    styleClass: 'w-full',
    style: { width: '100%' },
  }));

  /**
   * Giá trị đã lưu không còn trong danh mục (danh mục đổi, hoặc dữ liệu cũ) vẫn phải hiện được: thêm giá trị
   * hiện tại vào danh sách, nếu không combobox hiển thị rỗng dù bản ghi có dữ liệu — lỗi prototype ở màn Xem.
   */
  private withCurrent<T extends InspectionOrgOption>(options: T[], current?: string | null): InspectionOrgOption[] {
    return current && !options.some((o) => o.value === current) ? [{ value: current, label: current }, ...options] : options;
  }

  readonly provinceSelectOptions = computed(() => this.withCurrent(this.provinceOptions(), this.editData?.province));

  /** Chỉ giữ phường/xã đã lưu trong danh sách khi còn đang ở đúng tỉnh đã lưu; đổi tỉnh rồi thì nó không còn hợp lệ. */
  readonly wardSelectOptions = computed(() =>
    this.withCurrent(
      wardsOfProvince(this.selectedProvince(), this.provinceOptions(), this.allWardOptions()),
      this.selectedProvince() === this.editData?.province ? this.editData?.ward : undefined,
    ),
  );

  get title(): string {
    let key = 'editTitle';
    if (this.mode === 'create') {
      key = 'addTitle';
    } else if (this.mode === 'view') {
      key = 'viewTitle';
    }
    return this.translate.instant(`inspectionOrg.form.${key}`);
  }

  get attachments(): FormArray {
    return this.form.get('attachments') as FormArray;
  }

  readonly form = this.fb.group({
    id: [null as number | null],
    taxCode: ['', [Validators.required, requiredNoWhitespace, Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.TAX_CODE)]],
    name: ['', [Validators.required, requiredNoWhitespace, Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.NAME)]],
    shortName: ['', [Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.SHORT_NAME)]],
    orgTypes: [[] as string[], [requiredNonEmptyArray]],
    orgTypeOther: ['', [Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.ORG_TYPE_OTHER)]],
    representative: [
      '',
      [Validators.required, requiredNoWhitespace, Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.REPRESENTATIVE)],
    ],
    representativeIdNo: [
      '',
      [Validators.required, requiredNoWhitespace, Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.REPRESENTATIVE_ID_NO)],
    ],
    province: [null as string | null, [Validators.required, requiredNoWhitespace]],
    ward: [null as string | null, [Validators.required, requiredNoWhitespace]],
    address: ['', [Validators.required, requiredNoWhitespace, Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.ADDRESS)]],
    phone: [
      '',
      [
        Validators.required,
        requiredNoWhitespace,
        Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.PHONE),
        optionalPattern(INSPECTION_ORG_PATTERN.PHONE),
      ],
    ],
    email: ['', [Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.EMAIL), optionalPattern(INSPECTION_ORG_PATTERN.EMAIL)]],
    website: ['', [Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.WEBSITE)]],
    registrationNo: [
      '',
      [Validators.required, requiredNoWhitespace, Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.REGISTRATION_NO)],
    ],
    registrationEffectiveDate: [null as Date | null, [Validators.required]],
    registrationExpiryDate: [null as Date | null, [expiryNotBeforeEffective]],
    foundedDate: [null as Date | null, [Validators.required]],
    note: ['', [Validators.maxLength(INSPECTION_ORG_MAX_LENGTH.NOTE)]],
    attachments: this.fb.array([]),
  });

  /** Thông báo riêng cho từng validator (cmmValidation tự dựng câu mặc định cho `required`/`maxlength`). */
  get emailMessages(): Record<string, string> {
    return { pattern: this.translate.instant('inspectionOrg.message.emailInvalid') };
  }
  get phoneMessages(): Record<string, string> {
    return { pattern: this.translate.instant('inspectionOrg.message.phoneInvalid') };
  }
  get expiryMessages(): Record<string, string> {
    return { dateOrder: this.translate.instant('inspectionOrg.message.expiryBeforeEffective') };
  }

  ngOnInit(): void {
    this.buildAttachmentColumns();
    this.patchFormValues();
    this.applyModeState();
    this.wireDependentFields();
    this.initialSnapshot = this.snapshot();
    this.form.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.changed.set(this.snapshot() !== this.initialSnapshot));
    this.reloadMissingOptions();
  }

  /** Ảnh chụp giá trị form để so "đã đổi chưa" — `File` không serialize được nên thay bằng tên + dung lượng. */
  private snapshot(): string {
    const raw = this.form.getRawValue() as Record<string, unknown> & { attachments: Record<string, unknown>[] };
    return JSON.stringify({
      ...raw,
      attachments: raw.attachments.map(({ _file, ...rest }) => ({
        ...rest,
        hasFile: !!_file,
      })),
    });
  }

  /** Tỉnh → Phường/Xã (đổi tỉnh thì bỏ phường/xã đã chọn); Loại tổ chức → ô "khác" (bỏ tick "Khác" thì xoá chữ). */
  private wireDependentFields(): void {
    this.selectedProvince.set(this.form.controls.province.value);
    this.selectedOrgTypes.set(this.form.controls.orgTypes.value ?? []);

    this.form.controls.province.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((province) => {
      this.selectedProvince.set(province);
      this.form.controls.ward.setValue(null);
    });

    this.form.controls.orgTypes.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((types) => {
      this.selectedOrgTypes.set(types ?? []);
      if (!(types ?? []).includes(INSPECTION_ORG_OTHER_TYPE_CODE)) {
        this.form.controls.orgTypeOther.setValue('');
      }
    });

    // Ngày hết hiệu lực phụ thuộc Ngày hiệu lực: đổi một bên thì kiểm lại bên kia.
    this.form.controls.registrationEffectiveDate.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.form.controls.registrationExpiryDate.updateValueAndValidity());
  }

  /** Danh mục nhận từ màn danh sách rỗng (API chưa về lúc mở) thì nạp lại ngay trong dialog, không phụ thuộc màn gọi. */
  private reloadMissingOptions(): void {
    if (!this.orgTypeOptions().length) {
      this.apDomainService.getByTypeActive(INSPECTION_ORG_AP_DOMAIN.ORG_TYPE).subscribe({
        next: (rows) => this.orgTypeOptions.set(toCodeOptions(rows)),
        error: () => undefined,
      });
    }
    if (!this.provinceOptions().length) {
      this.apDomainService.getByTypeActive(INSPECTION_ORG_AP_DOMAIN.PROVINCE).subscribe({
        next: (rows) => this.provinceOptions.set(toProvinceOptions(rows)),
        error: () => undefined,
      });
    }
    if (!this.allWardOptions().length) {
      this.apDomainService.getByTypeActive(INSPECTION_ORG_AP_DOMAIN.WARD).subscribe({
        next: (rows) => this.allWardOptions.set(toWardOptions(rows)),
        error: () => undefined,
      });
    }
  }

  // ── tài liệu đính kèm: bảng `cdtnn-table` của core, mỗi dòng là một FormGroup ──
  @ViewChild('attContentCol', { static: true }) attContentCol!: TemplateRef<unknown>;
  @ViewChild('attFileCol', { static: true }) attFileCol!: TemplateRef<unknown>;
  @ViewChild('attActionCol', { static: true }) attActionCol!: TemplateRef<unknown>;

  /** Nguồn dữ liệu của bảng: các FormGroup của FormArray (signal để bảng OnPush nhận thay đổi). */
  readonly attachmentRows = signal<AbstractControl[]>([]);
  attachmentColumns: ColumnDefinition[][] = [];

  /** Chỉ số dòng trong FormArray theo FormGroup của dòng (ô trong bảng nhận `rowData` là chính FormGroup). */
  indexOfRow(row: unknown): number {
    return this.attachmentRows().indexOf(row as AbstractControl);
  }

  private syncAttachmentRows(): void {
    this.attachmentRows.set([...this.attachments.controls]);
  }

  private buildAttachmentColumns(): void {
    const columns: ColumnDefinition[] = [
      { header: 'inspectionOrg.field.attachmentContent', field: 'content', customTemplate: this.attContentCol, index: 1 },
      { header: 'inspectionOrg.field.attachmentFile', field: 'fileName', customTemplate: this.attFileCol, index: 2 },
    ];
    if (!this.isView) {
      columns.push({
        header: 'common.action',
        field: '',
        customTemplate: this.attActionCol,
        width: '90px',
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 3,
      });
    }
    this.attachmentColumns = [columns];
  }

  readonly attachmentAccept = ALLOWED_ATTACHMENT_ACCEPT;
  readonly attachmentLabel = ALLOWED_ATTACHMENT_LABEL;
  readonly maxAttachmentSizeMb = ATTACHMENT_MAX_SIZE_MB;
  readonly maxAttachments = ATTACHMENT_MAX_FILES;

  addAttachmentRow(att?: AttachmentDto): void {
    this.attachments.push(
      this.fb.group({
        linkId: [att?.linkId || null],
        documentId: [att?.documentId || null],
        fileId: [att?.fileId || null],
        content: [att?.content || ''],
        fileName: [att?.fileName || att?.name || ''],
        fileUrl: [att?.fileUrl || att?.key || ''],
        fileSize: [att?.fileSize || att?.size || null],
        _file: [null as File | null],
      }),
    );
    this.syncAttachmentRows();
  }

  removeAttachmentRow(index: number): void {
    this.attachments.removeAt(index);
    this.syncAttachmentRows();
  }

  onFileSelected(event: Event, index: number): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) {
      return;
    }
    if (!isAllowedAttachment(file.name)) {
      this.toastService.error(
        this.translate.instant('inspectionOrg.message.fileTypeInvalid', { allowed: ALLOWED_ATTACHMENT_LABEL }),
        file.name,
      );
      input.value = '';
      return;
    }
    if (file.size > ATTACHMENT_MAX_SIZE_MB * 1024 * 1024) {
      this.toastService.error(
        this.translate.instant('CDTNN_UPLOAD.INVALID_SIZE', { name: file.name, size: ATTACHMENT_MAX_SIZE_MB }),
      );
      input.value = '';
      return;
    }
    this.attachments.at(index).patchValue({
      linkId: null,
      documentId: null,
      fileId: null,
      fileUrl: null,
      fileName: file.name,
      fileSize: file.size,
      _file: file,
    });
  }

  downloadAttachment(index: number): void {
    const row = this.attachments.at(index);
    if (!row) {
      return;
    }
    const file = row.get('_file')?.value as File | null;
    const fileName = (row.get('fileName')?.value as string) || 'download';
    const fileId = row.get('fileId')?.value as number | null;
    const fileUrl = row.get('fileUrl')?.value as string | null;

    if (file) {
      this.saveBlob(file, fileName);
      return;
    }
    if (fileId || fileUrl) {
      this.service.downloadFile(fileId || undefined, fileUrl || undefined, fileName).subscribe({
        next: (blob: Blob) => this.saveBlob(blob, fileName),
        error: () => this.toastService.error(this.translate.instant('inspectionOrg.message.downloadAttachmentError')),
      });
    }
  }

  private saveBlob(blob: Blob, fileName: string): void {
    const url = window.URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = fileName;
    a.click();
    window.URL.revokeObjectURL(url);
  }

  // ── nạp / khóa form theo chế độ ──
  private patchFormValues(): void {
    const d = this.editData;
    if (!d) {
      return;
    }
    this.form.patchValue({
      id: d.id ?? null,
      taxCode: d.taxCode,
      name: d.name,
      shortName: d.shortName || '',
      orgTypes: d.orgTypes ?? [],
      orgTypeOther: d.orgTypeOther || '',
      representative: d.representative,
      representativeIdNo: d.representativeIdNo,
      province: d.province || null,
      ward: d.ward || null,
      address: d.address,
      phone: d.phone,
      email: d.email || '',
      website: d.website || '',
      registrationNo: d.registrationNo,
      registrationEffectiveDate: fromApiDate(d.registrationEffectiveDate),
      registrationExpiryDate: fromApiDate(d.registrationExpiryDate),
      foundedDate: fromApiDate(d.foundedDate),
      note: d.note || '',
    });
    this.attachments.clear();
    this.syncAttachmentRows();
    for (const att of d.attachments ?? []) {
      this.addAttachmentRow(att);
    }
  }

  private applyModeState(): void {
    if (this.isView) {
      this.form.disable();
    } else if (this.isEdit) {
      this.form.enable();
      this.form.controls.taxCode.disable();   // Mã (MST) là khóa nghiệp vụ, không đổi khi Sửa
    }
  }

  // ── đóng / lưu ──
  handleCancel(): void {
    if (this.isView || !this.changed()) {
      this.dialogRef.close();
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('inspectionOrg.message.exitConfirmTitle'),
        description: this.translate.instant('inspectionOrg.message.exitConfirmDesc'),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (ref: DynamicDialogRef) => {
          ref.close(true);
          this.dialogRef.close();
        },
        closeHandler: (ref: DynamicDialogRef) => ref.close(false),
      })
      .subscribe();
  }

  handleSubmit(): void {
    if (this.isView) {
      this.dialogRef.close();
      return;
    }
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      return;
    }

    this.submitting.set(true);
    const raw = this.form.getRawValue();
    const uploads = this.attachments.controls.map((ctrl) => this.toAttachment$(ctrl));

    (uploads.length > 0 ? forkJoin(uploads) : of([] as AttachmentDto[])).subscribe({
      next: (attachments) => {
        const payload: InspectionOrgDto = {
          id: this.isEdit ? this.editData?.id : undefined,
          taxCode: (raw.taxCode || '').trim(),
          name: (raw.name || '').trim(),
          shortName: raw.shortName || undefined,
          orgTypes: raw.orgTypes ?? [],
          orgTypeOther: this.showOrgTypeOther() ? raw.orgTypeOther || undefined : undefined,
          representative: raw.representative || '',
          representativeIdNo: raw.representativeIdNo || '',
          province: raw.province || '',
          ward: raw.ward || '',
          address: raw.address || '',
          phone: raw.phone || '',
          email: raw.email || undefined,
          website: raw.website || undefined,
          registrationNo: raw.registrationNo || '',
          registrationEffectiveDate: toApiDate(raw.registrationEffectiveDate) ?? '',
          registrationExpiryDate: toApiDate(raw.registrationExpiryDate) ?? undefined,
          foundedDate: toApiDate(raw.foundedDate) ?? '',
          note: raw.note || undefined,
          status: this.editData?.status ?? 1,
          attachments: attachments.filter((a) => a.content || a.fileName || a.fileUrl),   // bỏ dòng trống hoàn toàn
        };
        const request$ = this.isEdit ? this.service.update(payload) : this.service.create(payload);
        request$.pipe(finalize(() => this.submitting.set(false))).subscribe({
          next: (res) => this.dialogRef.close({ ...(res || payload), isEdit: this.isEdit }),
          error: () => undefined,   // lỗi hiển thị bởi interceptor chung (toast)
        });
      },
      error: () => this.submitting.set(false),
    });
  }

  /** Một dòng đính kèm → DTO gửi đi; tệp mới chọn thì upload lên storage trước và lấy khóa lưu trữ. */
  private toAttachment$(ctrl: AbstractControl) {
    const base = (): AttachmentDto => ({
      linkId: ctrl.get('linkId')?.value || undefined,
      documentId: ctrl.get('documentId')?.value || undefined,
      fileId: ctrl.get('fileId')?.value || undefined,
      content: ctrl.get('content')?.value || '',
    });
    const file = ctrl.get('_file')?.value as File | null;
    if (!file) {
      return of({
        ...base(),
        fileName: ctrl.get('fileName')?.value || '',
        fileUrl: ctrl.get('fileUrl')?.value || '',
        fileSize: ctrl.get('fileSize')?.value || undefined,
      } as AttachmentDto);
    }
    return this.service.uploadFile(file).pipe(
      map((res) => {
        const stored: UploadedFile = (res as { data?: UploadedFile }).data ?? res;
        return {
          ...base(),
          fileName: stored?.originalFilename || file.name,
          fileUrl: stored?.fullKey || stored?.key || '',
          fileSize: stored?.size || file.size,
          contentType: stored?.contentType || file.type || '',
        } as AttachmentDto;
      }),
      // Upload lỗi: vẫn lưu dòng với tên file, không khóa (giống GoodsCategory).
      catchError(() => of({ ...base(), fileName: file.name, fileSize: file.size } as AttachmentDto)),
    );
  }
}
