import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  ElementRef,
  inject,
  OnInit,
  signal,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CdtnnUploadTextPipe,
  CmmAutoFocusDirective,
  CmmButtonComponent,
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
import { focusFirstInvalidControl } from '@utils/focus-form-field';
import { requiredNoWhitespace } from '@utils/required-no-whitespace.validator';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { catchError, finalize, forkJoin, map, of } from 'rxjs';
import {
  GOODS_CATEGORY_CODE_PATTERN,
  GOODS_CATEGORY_MAX_LENGTH,
  GOODS_CATEGORY_PURPOSE_OTHER_CODE,
  GOODS_CATEGORY_PURPOSE_TYPE,
} from '../../constants/goods-category.const';
import { AttachmentDto, GoodsCategoryDialogMode, GoodsCategoryDto, GoodsCategorySaveRequest } from '../../dto/goods-category.dto';
import { DEFAULT_MINISTRY_OPTIONS } from '../../goods-category.facade';
import { ApDomainService } from '../../../ap-domain/services/ap-domain.service';
import { GoodsCategoryService } from '../../services/goods-category.service';

@Component({
  selector: 'cdtnn-goods-category-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    CmmMultiselectComponent,
    CmmSelectComponent,
    CmmAutoFocusDirective,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmTextareaDirective,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
    CdtnnUploadTextPipe,
    CDTNNTableModule,
  ],
  templateUrl: './goods-category-form-dialog.component.html',
  styleUrl: './goods-category-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsCategoryFormDialogComponent implements OnInit {
  readonly dialogRef = inject(DynamicDialogRef);
  private readonly config = inject(DynamicDialogConfig);
  private readonly service = inject(GoodsCategoryService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly fb = inject(FormBuilder);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly maxLength = GOODS_CATEGORY_MAX_LENGTH;
  readonly ministryOptions = signal(this.config.data?.ministryOptions || DEFAULT_MINISTRY_OPTIONS);
  readonly ministrySelectProps = computed<MultiselectProps>(() => ({
    options: this.ministryOptions(),
    optionLabel: 'label',
    optionValue: 'value',
    filter: true,
    placeholder: this.translate.instant('goodsCategory.field.ministryCodePlaceholder'),
    showToggleAll: false,
    maxSelectedLabels: 99,
    display: 'comma',
  }));
  readonly purposeOptions = signal<{ label: string; value: string }[]>(this.config.data?.purposeOptions || []);
  /** Hiện ô "Mục đích (Khác)" — theo giá trị `purpose` đang chọn. */
  readonly isPurposeOther = signal(false);

  submitting = signal(false);

  initialMode: GoodsCategoryDialogMode = this.config.data?.mode || 'create';
  mode: GoodsCategoryDialogMode = this.initialMode;
  editData?: GoodsCategoryDto = this.config.data?.editData;

  get title(): string {
    if (this.mode === 'create') {
      return this.translate.instant('goodsCategory.form.addTitle');
    }
    if (this.mode === 'copy') {
      return this.translate.instant('goodsCategory.form.copyTitle');
    }
    if (this.mode === 'view') {
      return this.translate.instant('goodsCategory.form.viewTitle');
    }
    return this.translate.instant('goodsCategory.form.editTitle');
  }

  get isView(): boolean {
    return this.mode === 'view';
  }

  /** Thêm mới / Nhân bản: mã nhập tay và nhận con trỏ đầu tiên; Sửa/Xem: mã khoá. */
  get isCodeEditable(): boolean {
    return this.mode === 'create' || this.mode === 'copy';
  }

  // Getter, không gán lúc khởi tạo: instant() lúc đó có thể chưa có bản dịch vi (ra tiếng Anh sau F5).
  get categoryCodeCustomMessages(): Record<string, string> {
    return { pattern: this.translate.instant('goodsCategory.message.categoryCodePattern') };
  }

  /** Gõ chữ thường tự đổi in hoa — mã chỉ nhận [A-Z0-9_-]. */
  onCategoryCodeInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    const upper = input.value.toUpperCase();
    if (upper !== input.value) {
      this.form.controls.categoryCode.setValue(upper);
    }
  }

  get isRecordActive(): boolean {
    return this.editData?.status !== 0;
  }

  get attachments(): FormArray {
    return this.form.get('attachments') as FormArray;
  }

  readonly form = this.fb.group({
    id: [null as number | null],
    // Nhập tay khi Thêm mới/Nhân bản (md 21/10); Sửa thì khoá — xem applyModeState.
    // Chỉ [A-Z0-9_-]: mã có thể nằm trong VALUE của AP_DOMAIN `{MENU_CODE}_CATEGORY_CODE` và query mà core không encode (khớp BE).
    categoryCode: [
      '',
      [
        Validators.required,
        requiredNoWhitespace,
        Validators.maxLength(GOODS_CATEGORY_MAX_LENGTH.CATEGORY_CODE),
        Validators.pattern(GOODS_CATEGORY_CODE_PATTERN),
      ],
    ],
    goodsClassName: [
      '',
      [Validators.required, requiredNoWhitespace, Validators.maxLength(GOODS_CATEGORY_MAX_LENGTH.GOODS_CLASS_NAME)],
    ],
    ministryCodes: [
      [] as string[],
      [
        Validators.required,
        (control: AbstractControl) =>
          Array.isArray(control.value) && control.value.length > 0 ? null : { required: true },
      ],
    ],
    purpose: [null as string | null, [Validators.required]],
    // Bắt buộc + ≤ 100 ký tự CHỈ khi purpose = KHAC — validator gắn/gỡ trong `syncPurposeOther`.
    purposeOther: [''],
    description: ['', [Validators.maxLength(GOODS_CATEGORY_MAX_LENGTH.DESCRIPTION)]],
    attachments: this.fb.array([]),
  });

  ngOnInit(): void {
    this.buildAttachmentColumns();
    this.patchFormValues();
    this.applyModeState();
    this.syncPurposeOther(this.form.controls.purpose.value);
    this.form.controls.purpose.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((purpose) => this.syncPurposeOther(purpose));
    this.reloadMinistryOptions();
    this.reloadPurposeOptions();
  }

  /**
   * Mục đích = KHAC ⇒ hiện + bắt buộc + ≤ 100 ký tự cho `purposeOther`; mã khác ⇒ ẩn, gỡ validator
   * và xoá giá trị (không để chữ cũ lọt vào payload).
   */
  private syncPurposeOther(purpose: string | null): void {
    const ctrl = this.form.controls.purposeOther;
    const isOther = purpose === GOODS_CATEGORY_PURPOSE_OTHER_CODE;
    this.isPurposeOther.set(isOther);
    if (isOther) {
      ctrl.setValidators([
        Validators.required,
        requiredNoWhitespace,
        Validators.maxLength(GOODS_CATEGORY_MAX_LENGTH.PURPOSE_OTHER),
      ]);
    } else {
      ctrl.clearValidators();
      ctrl.setValue('', { emitEvent: false });
    }
    ctrl.updateValueAndValidity({ emitEvent: false });
  }

  /** Mục đích lấy từ AP_DOMAIN TYPE = PURPOSE; nạp lại trong dialog như Bộ/ngành (không phụ thuộc bản chụp lúc mở). */
  private reloadPurposeOptions(): void {
    this.apDomainService.getByTypeActive(GOODS_CATEGORY_PURPOSE_TYPE).subscribe({
      next: (rows) => {
        if (rows?.length) {
          this.purposeOptions.set(rows.map((row) => ({ value: row.code, label: row.name })));
        }
      },
      error: () => undefined,
    });
  }

  /**
   * DTNN_2026_PM-137 / -139: Bộ/ngành quản lý lấy từ AP_DOMAIN type = MINISTRY.
   *
   * Trước đây dialog chỉ dùng BẢN CHỤP options do facade truyền sang lúc mở. Bản chụp đó
   * rỗng hoặc cũ (API AP_DOMAIN lỗi/chưa về, hoặc store vừa bị reset) thì multiselect
   * không tìm được nhãn cho mã đã lưu và hiển thị rỗng/null, dù bản ghi vẫn có dữ liệu.
   * Nạp lại ngay trong dialog để không phụ thuộc trạng thái của màn danh sách.
   */
  private reloadMinistryOptions(): void {
    this.apDomainService.getByTypeActive('MINISTRY').subscribe({
      next: (rows) => {
        if (rows?.length) {
          this.ministryOptions.set(rows.map((row) => ({ value: row.code, label: `${row.code} - ${row.name}` })));
        }
      },
      // Lỗi thì giữ nguyên options đang có — không làm rỗng dropdown đang dùng được.
      error: () => undefined,
    });
  }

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

  // ── tài liệu đính kèm: bảng `cdtnn-table` của core, mỗi dòng là một FormGroup (khuôn inspection-org-form-dialog) ──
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
      { header: 'goodsCategory.field.attachmentContent', field: 'content', customTemplate: this.attContentCol, index: 1 },
      { header: 'goodsCategory.field.attachmentFile', field: 'fileName', customTemplate: this.attFileCol, index: 2 },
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

  /** accept của <input type="file"> — chặn sẵn ở hộp thoại chọn file (DTNN_2026_PM-134) */
  readonly attachmentAccept = ALLOWED_ATTACHMENT_ACCEPT;
  /** DTNN_2026_PM-293: 3 ràng buộc in ngay dưới lưới đính kèm — định dạng · dung lượng · số tệp. */
  readonly attachmentLabel = ALLOWED_ATTACHMENT_LABEL;
  readonly maxAttachmentSizeMb = ATTACHMENT_MAX_SIZE_MB;
  readonly maxAttachments = ATTACHMENT_MAX_FILES;

  onFileSelected(event: Event, index: number): void {
    const input = event.target as HTMLInputElement;
    if (input.files && input.files.length > 0) {
      const file = input.files[0];
      // DTNN_2026_PM-134: chỉ nhận đúng danh sách định dạng BA chốt; .csv trước đây lọt lưới.
      if (!isAllowedAttachment(file.name)) {
        this.toastService.error(
          this.translate.instant('goodsCategory.message.fileTypeInvalid', { allowed: ALLOWED_ATTACHMENT_LABEL }),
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
  }

  downloadAttachment(index: number): void {
    const row = this.attachments.at(index);
    if (!row) {
      return;
    }
    const file = row.get('_file')?.value as File | null;
    const fileName = row.get('fileName')?.value || 'download';
    const fileId = row.get('fileId')?.value as number | null;
    const fileUrl = row.get('fileUrl')?.value as string | null;

    if (file) {
      const url = window.URL.createObjectURL(file);
      const a = document.createElement('a');
      a.href = url;
      a.download = fileName;
      a.click();
      window.URL.revokeObjectURL(url);
      return;
    }

    if (fileId || fileUrl) {
      this.service.downloadFile(fileId || undefined, fileUrl || undefined, fileName).subscribe({
        next: (blob: Blob) => {
          const url = window.URL.createObjectURL(blob);
          const a = document.createElement('a');
          a.href = url;
          a.download = fileName;
          a.click();
          window.URL.revokeObjectURL(url);
        },
        error: () => {
          this.toastService.error(this.translate.instant('goodsCategory.message.downloadAttachmentError'));
        },
      });
    }
  }

  selectedMinistryLabels(): string {
    const rawCodes = this.form.controls.ministryCodes.value || [];
    const opts = this.ministryOptions();
    const labels = rawCodes.map((c: string) => {
      const opt = opts.find((o: { value?: any; label?: string }) => o.value === c);
      return opt ? opt.label : c;
    });
    return labels.length ? labels.join(', ') : '—';
  }

  private patchFormValues(): void {
    if (!this.editData) {
      return;
    }

    let codes: string[] = [];
    if (Array.isArray(this.editData.ministryCodes) && this.editData.ministryCodes.length) {
      codes = this.editData.ministryCodes;
    } else if (this.editData.ministryCode) {
      codes = this.editData.ministryCode
        .split(/[,;]/)
        .map((s) => {
          const trimmed = s.trim();
          return trimmed.includes(' - ') ? trimmed.split(' - ')[0].trim() : trimmed;
        })
        .filter(Boolean);
    }

    const isCopy = this.mode === 'copy';
    this.form.patchValue({
      id: isCopy ? null : this.editData.id,
      categoryCode: isCopy ? '' : (this.editData.categoryCode ?? ''),
      goodsClassName: this.editData.categoryName || this.editData.goodsClassName,
      ministryCodes: codes,
      purpose: this.editData.purpose || null,
      purposeOther: this.editData.purposeOther || '',
      description: this.editData.description || '',
    });

    this.attachments.clear();
    this.syncAttachmentRows();
    if (this.editData.attachments?.length) {
      for (const att of this.editData.attachments) {
        if (isCopy) {
          this.addAttachmentRow({
            ...att,
            linkId: undefined,
            documentId: undefined,
            fileId: undefined,
          });
        } else {
          this.addAttachmentRow(att);
        }
      }
    }
  }

  private applyModeState(): void {
    if (this.mode === 'view') {
      this.form.disable();
    } else {
      this.form.enable();
      // Mã là khoá chính: không sửa được khi Cập nhật.
      if (!this.isCodeEditable) {
        this.form.controls.categoryCode.disable();
      }
    }
  }

  handleCancel(): void {
    if (this.isView || !this.form.dirty) {
      this.dialogRef.close();
      return;
    }

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('goodsCategory.message.exitConfirmTitle'),
        description: this.translate.instant('goodsCategory.message.exitConfirmDesc'),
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
      // Quy định chung #34: báo lỗi xong con trỏ về trường lỗi ĐẦU TIÊN (theo thứ tự trên form).
      focusFirstInvalidControl(this.form, this.host.nativeElement);
      return;
    }

    this.submitting.set(true);
    const raw = this.form.getRawValue();
    const isEdit = this.mode === 'edit' && !!this.editData?.id;
    const selectedCodes = (raw.ministryCodes as string[]) || [];

    // Xử lý upload các file đính kèm mới lên MinIO qua storage API
    const uploadTasks = this.attachments.controls.map((ctrl) => {
      const file: File | null = ctrl.get('_file')?.value;
      if (file) {
        return this.service.uploadFile(file).pipe(
          map((res: any) => {
            const stored = res?.data || res;
            return {
              linkId: ctrl.get('linkId')?.value || undefined,
              documentId: ctrl.get('documentId')?.value || undefined,
              fileId: ctrl.get('fileId')?.value || undefined,
              content: ctrl.get('content')?.value || '',
              fileName: stored?.originalFilename || file.name,
              fileUrl: stored?.fullKey || stored?.key || '',
              fileSize: stored?.size || file.size,
              contentType: stored?.contentType || file.type || '',
            } as AttachmentDto;
          }),
          catchError(() =>
            of({
              linkId: ctrl.get('linkId')?.value || undefined,
              documentId: ctrl.get('documentId')?.value || undefined,
              fileId: ctrl.get('fileId')?.value || undefined,
              content: ctrl.get('content')?.value || '',
              fileName: file.name,
              fileSize: file.size,
            } as AttachmentDto),
          ),
        );
      }
      return of({
        linkId: ctrl.get('linkId')?.value || undefined,
        documentId: ctrl.get('documentId')?.value || undefined,
        fileId: ctrl.get('fileId')?.value || undefined,
        content: ctrl.get('content')?.value || '',
        fileName: ctrl.get('fileName')?.value || '',
        fileUrl: ctrl.get('fileUrl')?.value || '',
        fileSize: ctrl.get('fileSize')?.value || undefined,
      } as AttachmentDto);
    });

    const tasks = uploadTasks.length > 0 ? forkJoin(uploadTasks) : of([]);

    tasks.subscribe({
      next: (uploadedAttachments) => {
        const payload: GoodsCategorySaveRequest = {
          id: isEdit ? this.editData?.id : undefined,
          categoryCode: isEdit ? this.editData?.categoryCode : raw.categoryCode,
          categoryName: (raw.goodsClassName || '').trim(),
          goodsClassName: (raw.goodsClassName || '').trim(),
          ministryCodes: selectedCodes,
          ministryCode: selectedCodes.join(','),
          purpose: raw.purpose || null,
          purposeOther: raw.purpose === GOODS_CATEGORY_PURPOSE_OTHER_CODE ? (raw.purposeOther || '').trim() : null,
          description: (raw.description || '').trim(),
          status: this.editData?.status ?? 1,
          attachments: uploadedAttachments,
        };

        const req = isEdit ? this.service.update(payload) : this.service.create(payload);

        req.pipe(finalize(() => this.submitting.set(false))).subscribe({
          next: (res) => {
            this.dialogRef.close({ ...(res || payload), isEdit });
          },
          error: () => {
            // Interceptor handles toast error
          },
        });
      },
      error: () => {
        this.submitting.set(false);
      },
    });
  }
}
