import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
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
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CdtnnUploadTextPipe,
  CmmAutoFocusDirective,
  CmmButtonComponent,
  CmmCheckboxComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextareaDirective,
  CmmTextDirective,
  ColumnDefinition,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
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
import {
  focusElement,
  focusFirstInvalidControl,
  focusFormControl,
  isAlreadyExistsError,
} from '@utils/focus-form-field';
import { requiredNoWhitespace } from '@utils/required-no-whitespace.validator';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { catchError, forkJoin, map, Observable, of, startWith, switchMap, tap } from 'rxjs';
import {
  buildGoodsCategoryDisplayLabel,
  buildGoodsNameOptions,
  buildSpecOptions,
  getDataTypeOptions,
  getGoodsCategoryOptions,
  GoodsRow,
  isSpecApplicableCategory,
  isValuelistDataType,
  normalizeCode,
  normalizeDataType,
  OptionItem,
} from '../../constants/goods-attribute.const';
import {
  GoodsAttribute,
  GoodsAttributeAttachment,
  GoodsAttributeDialogMode,
  GoodsAttributeFormDialogData,
  GoodsAttributeValue,
} from '../../dto/goods-attribute.dto';
import { GoodsAttributeService } from '../../services/goods-attribute.service';

/** Ô Nội dung của bảng File đính kèm — DOCUMENT.DESCRIPTION VARCHAR2(500) đếm BYTE (chữ có dấu ~3 byte). */
export const ATTACHMENT_CONTENT_MAX_LENGTH = 150;

/** Đuôi tệp trình duyệt tự hiển thị được ở tab mới (khuôn QualityFileDownloadService); đuôi khác thì tải về. */
const PREVIEW_MIME: Record<string, string> = {
  pdf: 'application/pdf',
  png: 'image/png',
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  gif: 'image/gif',
  bmp: 'image/bmp',
  webp: 'image/webp',
  txt: 'text/plain;charset=utf-8',
};
/** Giữ blob URL đủ lâu để tab mới nạp xong rồi mới thu hồi. */
const PREVIEW_REVOKE_DELAY_MS = 60_000;

export interface ValuelistRowItem {
  valueCode: string;
  valueLabel: string;
}

@Component({
  selector: 'cdtnn-goods-attribute-form-dialog',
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
    CmmAutoFocusDirective,
    CmmCheckboxComponent,
    CmmTextareaDirective,
    ValidationDirective,
    CdtnnUploadTextPipe,
    CDTNNTableModule,
  ],
  templateUrl: './goods-attribute-form-dialog.component.html',
  styleUrl: './goods-attribute-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsAttributeFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(GoodsAttributeService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  private readonly dialogData = this.dialogConfig.data as GoodsAttributeFormDialogData | undefined;

  readonly mode = signal<GoodsAttributeDialogMode>(this.dialogData?.mode ?? 'add');
  readonly editData = this.dialogData?.editData;

  readonly isView = signal(this.mode() === 'view');
  readonly isEdit = signal(this.mode() === 'edit');
  readonly isCopy = signal(this.mode() === 'copy');
  readonly submitting = signal(false);

  readonly dataTypeOptions = getDataTypeOptions(this.translate);
  readonly goodsCategoryOptions = signal<OptionItem<number | null>[]>(getGoodsCategoryOptions(this.translate));
  /** Dòng Danh mục hàng DTQG mọi cấp của Loại hàng đang chọn — Tên hàng và Quy cách cùng lọc từ đây. */
  private readonly goodsRows = signal<GoodsRow[]>([]);
  private readonly selectedCategoryId = signal(0);
  private readonly selectedGoodsId = signal(0);
  private readonly selectedSpecGoodsId = signal(0);

  /** Ô Tên hàng — cấp 2 (không có `parentId`); nạp lại mỗi khi đổi Loại hàng hóa áp dụng (cascade). */
  readonly goodsOptions = computed(() =>
    this.withSavedFallback(
      buildGoodsNameOptions(this.goodsRows(), this.allLabel()),
      this.selectedGoodsId(),
      this.editData?.goodsId,
      this.editData?.goodsName,
    ),
  );

  /** Ô Quy cách/chủng loại — cấp 3 có `parentId` = Tên hàng đang chọn; đổi Tên hàng là danh sách đổi theo. */
  readonly specOptions = computed(() =>
    this.withSavedFallback(
      buildSpecOptions(this.goodsRows(), this.selectedGoodsId(), this.allLabel()),
      this.selectedSpecGoodsId(),
      this.editData?.specGoodsId,
      this.editData?.specGoodsName,
    ),
  );

  /**
   * Quy cách/chủng loại chỉ hiện với 2 loại Vật tư (xem `isSpecApplicableCategory` về giả định nhận diện
   * theo tên). Ưu tiên `rawName` (tên gốc từ API) để không phụ thuộc ngôn ngữ giao diện.
   */
  readonly showSpec = computed(() => {
    const opt = this.goodsCategoryOptions().find((o) => o.value === this.selectedCategoryId());
    return isSpecApplicableCategory(opt?.rawName ?? opt?.label);
  });

  /**
   * Bảng File đính kèm (md 20/10: Editable Table — Nội dung · Tên file, nút + thêm dòng). Mỗi dòng là 1 object;
   * dòng mới chưa chọn file có `name` rỗng — khi Lưu dòng không có file bị bỏ qua.
   */
  readonly attachments = signal<GoodsAttributeAttachment[]>([]);

  // Signal reactivity for valuelist
  readonly isValuelist = signal<boolean>(false);
  readonly valuelistRows = signal<ValuelistRowItem[]>([]);

  // Form definition
  form!: FormGroup;

  private allLabel(): string {
    return this.translate.instant('goodsAttribute.goodsCategoryOptions.all') || 'Tất cả';
  }

  /** Mặt hàng/quy cách đã lưu nay Hết hiệu lực vẫn phải hiện đúng tên, không rơi về ô trống. */
  private withSavedFallback(
    opts: OptionItem<number>[],
    current: number,
    savedId: number | null | undefined,
    savedName: string | undefined,
  ): OptionItem<number>[] {
    const missing = current > 0 && current === Number(savedId) && !opts.some((o) => o.value === current);
    return missing ? [...opts, { value: current, label: savedName || String(current) }] : opts;
  }

  get codeCustomMessages(): Record<string, string> {
    return {
      pattern: this.translate.instant('goodsAttribute.message.codeInvalidPattern'),
    };
  }

  onCodeInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (input?.value) {
      const upper = input.value.toUpperCase();
      if (upper !== input.value) {
        this.form.get('maThuocTinh')?.setValue(upper, { emitEvent: false });
      }
    }
  }

  // ── Danh sách giá trị: bảng `cdtnn-table` của core; ô nhập/nút đặt trong ng-template ngoài mọi @if ──
  @ViewChild('valDeleteCol', { static: true }) valDeleteCol!: TemplateRef<unknown>;
  @ViewChild('valSortCol', { static: true }) valSortCol!: TemplateRef<unknown>;
  @ViewChild('valCodeCol', { static: true }) valCodeCol!: TemplateRef<unknown>;
  @ViewChild('valLabelCol', { static: true }) valLabelCol!: TemplateRef<unknown>;
  @ViewChild('valCodeHeader', { static: true }) valCodeHeader!: TemplateRef<unknown>;
  @ViewChild('valLabelHeader', { static: true }) valLabelHeader!: TemplateRef<unknown>;

  valuelistColumns: ColumnDefinition[][] = [];

  // ── Bảng File đính kèm: `cdtnn-table` của core (khuôn màn Danh mục loại hàng hóa) ──
  @ViewChild('attActionCol', { static: true }) attActionCol!: TemplateRef<unknown>;
  @ViewChild('attContentCol', { static: true }) attContentCol!: TemplateRef<unknown>;
  @ViewChild('attFileCol', { static: true }) attFileCol!: TemplateRef<unknown>;

  attachmentColumns: ColumnDefinition[][] = [];
  readonly attachmentContentMaxLength = ATTACHMENT_CONTENT_MAX_LENGTH;
  readonly attachmentLabel = ALLOWED_ATTACHMENT_LABEL;

  /** Giữ dòng theo CHỈ SỐ: Lên/Xuống đổi chỗ object dòng — track theo object thì bảng dựng lại `<tr>`, ô đang nhập mất focus. */
  readonly trackValueRowByIndex = (index: number): number => index;

  /** Chỉ số dòng theo object dòng (ô trong bảng nhận `rowData`, không nhận chỉ số). */
  indexOfValueRow(row: unknown): number {
    return this.valuelistRows().indexOf(row as ValuelistRowItem);
  }

  private buildValuelistColumns(): void {
    const input = { noEllipsis: true, showTooltip: false };
    const columns: ColumnDefinition[] = [];
    if (!this.isView()) {
      columns.push(
        {
          header: 'goodsAttribute.form.delete',
          field: '',
          customTemplate: this.valDeleteCol,
          width: '64px',
          tdClassName: 'text-center',
          thClassName: 'text-center',
          noEllipsis: true,
          showTooltip: false,
          index: 1,
        },
        {
          header: 'goodsAttribute.valuelist.sort',
          field: '',
          customTemplate: this.valSortCol,
          width: '112px',
          tdClassName: 'text-center',
          thClassName: 'text-center',
          // 2 nút lên/xuống trên 1 dòng — để core cắt chữ là mất nút xuống (hiện "^ …").
          noEllipsis: true,
          showTooltip: false,
          index: 2,
        },
      );
    }
    columns.push(
      {
        header: 'goodsAttribute.valuelist.code',
        field: 'valueCode',
        headerTemplate: this.valCodeHeader,
        customTemplate: this.valCodeCol,
        width: '35%',
        ...input,
        index: 3,
      },
      {
        header: 'goodsAttribute.valuelist.label',
        field: 'valueLabel',
        headerTemplate: this.valLabelHeader,
        customTemplate: this.valLabelCol,
        ...input,
        index: 4,
      },
    );
    this.valuelistColumns = [columns];
  }

  /** md: cột Hành động · STT · Nội dung · Tên file — Hành động (Xem / xóa dòng) đứng đầu như bảng Giá trị. */
  private buildAttachmentColumns(): void {
    const cell = { noEllipsis: true, showTooltip: false };
    this.attachmentColumns = [
      [
        {
          header: 'common.action',
          field: '',
          customTemplate: this.attActionCol,
          width: '96px',
          tdClassName: 'text-center',
          thClassName: 'text-center',
          ...cell,
          index: 1,
        },
        {
          header: 'goodsAttribute.field.attachmentContent',
          field: 'content',
          customTemplate: this.attContentCol,
          width: '45%',
          ...cell,
          index: 2,
        },
        {
          header: 'goodsAttribute.field.attachmentFile',
          field: 'name',
          customTemplate: this.attFileCol,
          ...cell,
          index: 3,
        },
      ],
    ];
  }

  /** Chỉ số dòng theo object dòng (ô trong bảng nhận `rowData`, không nhận chỉ số). */
  indexOfAttachment(row: unknown): number {
    return this.attachments().indexOf(row as GoodsAttributeAttachment);
  }

  ngOnInit(): void {
    this.buildValuelistColumns();
    this.buildAttachmentColumns();
    this.service.getGoodsCategoryOptions().subscribe({
      next: (opts) => {
        const resultOpts = [...opts];
        const currentCatId = this.editData?.goodsCategoryId ? Number(this.editData.goodsCategoryId) : null;
        if (currentCatId && !resultOpts.some((o) => o.value === currentCatId)) {
          const fallbackLabel = this.service.resolveGoodsLabel(
            this.editData?.goodsCategoryCode || '',
            this.editData?.goodsCategoryName || String(currentCatId),
          );
          resultOpts.push({
            value: currentCatId,
            label: fallbackLabel,
            displayLabel: buildGoodsCategoryDisplayLabel(this.editData?.goodsCategoryCode || '', fallbackLabel),
          });
        }
        this.goodsCategoryOptions.set(resultOpts);
        this.cdr.markForCheck();
      },
    });
    this.initForm();

    if (this.editData?.id) {
      this.service.getById(this.editData.id).subscribe({
        next: (fullData) => {
          if (fullData) {
            if (fullData.fileDinhKem && fullData.fileDinhKem.length > 0) {
              this.attachments.set([...fullData.fileDinhKem]);
            }
            const fullList = fullData.giaTri || fullData.values;
            if (fullList && fullList.length > 0) {
              this.valuelistRows.set(
                fullList.map((v) => ({
                  valueCode: v.valueCode || '',
                  valueLabel: v.valueLabel || '',
                })),
              );
            }
            this.cdr.markForCheck();
          }
        },
      });
    }
  }

  get isSystemRecord(): boolean {
    const isSys: any = this.editData?.isSystem;
    const isSysFlag: any = this.editData?.thuocTinhHeThong;
    return isSys === 1 || isSys === true || isSys === '1' || isSysFlag === true || isSysFlag === 1 || isSysFlag === '1';
  }

  private initForm(): void {
    const data = this.editData;

    const rawDataType = data?.kieuDuLieu || data?.dataType;
    const initialDataType = rawDataType ? normalizeDataType(rawDataType) : null;

    const initialGoodsCategoryId = data?.goodsCategoryId ? Number(data.goodsCategoryId) : 0;
    const initialGoodsId = data?.goodsId ? Number(data.goodsId) : 0;
    const initialSpecGoodsId = data?.specGoodsId ? Number(data.specGoodsId) : 0;
    this.selectedCategoryId.set(initialGoodsCategoryId);
    this.selectedGoodsId.set(initialGoodsId);
    this.selectedSpecGoodsId.set(initialSpecGoodsId);

    const isChecked = (val: any) => val === true || val === 1 || val === '1' || val === 'true';
    const initialBatBuoc = isChecked(data?.batBuoc) || isChecked(data?.isRequired);
    const initialThuocTinhHeThong = isChecked(data?.thuocTinhHeThong) || isChecked(data?.isSystem);

    const initialCode = this.isCopy() ? '' : data?.attributeCode || data?.maThuocTinh || '';

    this.form = this.fb.group({
      maThuocTinh: [
        {
          value: initialCode,
          disabled: this.isView() || this.isEdit(),
        },
        // DTNN_2026_PM-153: BA chốt mã thuộc tính tối đa 50 (DB đã nới VARCHAR2(50))
        [Validators.required, Validators.maxLength(50), Validators.pattern(/^[A-Z0-9_-]+$/)],
      ],
      tenThuocTinh: [
        {
          value: data?.tenThuocTinh || data?.attributeName || '',
          disabled: this.isView(),
        },
        // Quy định chung #32: chuỗi toàn dấu cách coi như bỏ trống (báo tại ô, không đợi backend).
        [Validators.required, requiredNoWhitespace, Validators.maxLength(100)],
      ],
      kieuDuLieu: [{ value: initialDataType, disabled: this.isView() }, [Validators.required]],
      donViDo: [
        {
          value: data?.donViDo || data?.measureUnit || '',
          disabled: this.isView(),
        },
        [Validators.maxLength(50)],
      ],
      goodsCategoryId: [{ value: initialGoodsCategoryId, disabled: this.isView() }],
      goodsId: [{ value: initialGoodsId, disabled: this.isView() }],
      specGoodsId: [{ value: initialSpecGoodsId, disabled: this.isView() }],
      moTa: [
        {
          value: data?.moTa || data?.description || '',
          disabled: this.isView(),
        },
        [Validators.maxLength(1000)],
      ],
      batBuoc: [{ value: initialBatBuoc, disabled: this.isView() }],
      thuocTinhHeThong: [{ value: initialThuocTinhHeThong, disabled: this.isView() }],
    });

    this.isValuelist.set(isValuelistDataType(initialDataType));

    // Populate initial valuelist if any
    const initialList = data?.giaTri || data?.values;
    if (initialList && initialList.length > 0) {
      this.valuelistRows.set(
        initialList.map((v) => ({
          valueCode: v.valueCode || '',
          valueLabel: v.valueLabel || '',
        })),
      );
    } else if (this.isValuelist() && !this.isView()) {
      this.valuelistRows.set([{ valueCode: '', valueLabel: '' }]);
    } else {
      this.valuelistRows.set([]);
    }

    // Attachments
    if (data?.fileDinhKem && data.fileDinhKem.length > 0) {
      this.attachments.set([...data.fileDinhKem]);
    }

    // Watch kieuDuLieu changes
    this.form.get('kieuDuLieu')?.valueChanges.subscribe((newType) => {
      const isList = isValuelistDataType(newType);
      this.isValuelist.set(isList);
      if (!isList) {
        this.valuelistRows.set([]);
      } else if (this.valuelistRows().length === 0 && !this.isView()) {
        this.valuelistRows.set([{ valueCode: '', valueLabel: '' }]);
      }
      this.cdr.markForCheck();
    });

    // Cascade: Loại hàng → Tên hàng → Quy cách/chủng loại. Đổi cấp trên thì reset mọi cấp dưới về "Tất cả"
    // (value 0). `switchMap` bỏ phản hồi của loại cũ — đổi loại nhanh mà phản hồi về lệch thứ tự thì danh
    // sách vẫn khớp loại đang chọn (không thì backend chặn `categoryMismatch` lúc Lưu).
    const goodsCategoryCtrl = this.form.get('goodsCategoryId');
    const goodsCtrl = this.form.get('goodsId');
    const specCtrl = this.form.get('specGoodsId');

    goodsCtrl?.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((goodsId) => {
      this.selectedGoodsId.set(Number(goodsId) || 0);
      specCtrl?.setValue(0);
    });
    specCtrl?.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((specId) => this.selectedSpecGoodsId.set(Number(specId) || 0));

    goodsCategoryCtrl?.valueChanges
      .pipe(
        tap((categoryId) => {
          this.selectedCategoryId.set(Number(categoryId) || 0);
          goodsCtrl?.setValue(0);
        }),
        startWith(initialGoodsCategoryId),
        switchMap((categoryId) => this.service.getGoodsRows(categoryId)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((rows) => {
        this.goodsRows.set(rows);
        this.cdr.markForCheck();
      });
  }

  handleCodeBlur(): void {
    const ctrl = this.form.get('maThuocTinh');
    if (ctrl?.value && typeof ctrl.value === 'string') {
      const trimmed = ctrl.value.trim();
      if (ctrl.value !== trimmed) {
        ctrl.setValue(trimmed);
      }
    }
  }

  addValueRow(): void {
    if (this.isView()) {
      return;
    }
    this.valuelistRows.update((rows) => [...rows, { valueCode: '', valueLabel: '' }]);
    this.cdr.markForCheck();
  }

  removeValueRow(index: number): void {
    if (this.isView()) {
      return;
    }
    this.valuelistRows.update((rows) => rows.filter((_, i) => i !== index));
    this.cdr.markForCheck();
  }

  moveValueRow(index: number, direction: -1 | 1): void {
    if (this.isView()) {
      return;
    }
    if (index < 0) {
      return;
    }
    const target = index + direction;
    const rows = [...this.valuelistRows()];
    if (target < 0 || target >= rows.length) {
      return;
    }
    const temp = rows[index];
    rows[index] = rows[target];
    rows[target] = temp;
    this.valuelistRows.set(rows);
    this.cdr.markForCheck();
  }

  /**
   * Sửa TẠI CHỖ, giữ nguyên object dòng: ô trong `cdtnn-table` tra chỉ số bằng `indexOfValueRow(object)`. Thay object
   * mới thì phím gõ nhanh (trước lượt change detection kế tiếp) tra ra -1 và rơi mất. Mảng vẫn tạo mới để signal báo đổi.
   */
  updateValueCode(index: number, code: string): void {
    if (index < 0) {
      return;
    }
    const row = this.valuelistRows()[index];
    if (row) {
      row.valueCode = code;
      this.valuelistRows.set([...this.valuelistRows()]);
    }
  }

  updateValueLabel(index: number, label: string): void {
    if (index < 0) {
      return;
    }
    const row = this.valuelistRows()[index];
    if (row) {
      row.valueLabel = label;
      this.valuelistRows.set([...this.valuelistRows()]);
    }
  }

  /** accept của <input type="file"> — chặn sẵn ở hộp thoại chọn file (DTNN_2026_PM-151) */
  readonly attachmentAccept = ALLOWED_ATTACHMENT_ACCEPT;
  readonly maxAttachmentSizeMb = ATTACHMENT_MAX_SIZE_MB;
  readonly maxAttachments = ATTACHMENT_MAX_FILES;

  addAttachmentRow(): void {
    if (this.isView() || this.attachments().length >= this.maxAttachments) {
      return;
    }
    this.attachments.update((arr) => [...arr, { name: '', content: '' }]);
    this.form.markAsDirty();
    this.cdr.markForCheck();
  }

  /** Sửa TẠI CHỖ object dòng (cùng lý do `updateValueCode`): thay object mới là ô đang gõ mất phím. */
  updateAttachmentContent(index: number, content: string): void {
    const row = index >= 0 ? this.attachments()[index] : undefined;
    if (!row) {
      return;
    }
    row.content = content;
    this.attachments.set([...this.attachments()]);
    this.form.markAsDirty();
  }

  /** Chọn tệp cho 1 dòng — chặn định dạng (DTNN_2026_PM-151) và dung lượng ngay khi chọn. */
  onAttachmentFileSelected(event: Event, index: number): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    const row = index >= 0 ? this.attachments()[index] : undefined;
    if (!(file && row)) {
      return;
    }
    input.value = '';
    if (!isAllowedAttachment(file.name)) {
      this.toastService.error(
        this.translate.instant('goodsAttribute.message.fileTypeInvalid', { allowed: ALLOWED_ATTACHMENT_LABEL }),
        file.name,
      );
      return;
    }
    if (file.size > ATTACHMENT_MAX_SIZE_MB * 1024 * 1024) {
      this.toastService.error(
        this.translate.instant('CDTNN_UPLOAD.INVALID_SIZE', { name: file.name, size: ATTACHMENT_MAX_SIZE_MB }),
      );
      return;
    }
    // Chọn lại tệp cho dòng đã lưu = tệp mới: bỏ id cũ để BE tạo DOCUMENT mới, tệp cũ bị gỡ khi Lưu.
    this.attachments.update((arr) =>
      arr.map((att, i) =>
        i === index ? { content: att.content, name: file.name, size: file.size, file } : att,
      ),
    );
    this.form.markAsDirty();
    this.cdr.markForCheck();
  }

  /**
   * Nút Xem (md 20/10: xem trước tài liệu đã tải lên). PDF/ảnh/txt mở ở tab mới; định dạng trình duyệt không
   * hiển thị được (Word, Excel…) thì tải về. Tab mở NGAY trong sự kiện click — đợi request xong mới mở là bị chặn popup.
   */
  previewAttachment(att: GoodsAttributeAttachment): void {
    const mime = PREVIEW_MIME[(att.name || '').split('.').pop()?.toLowerCase() ?? ''];
    if (!mime) {
      this.downloadAttachment(att);
      return;
    }
    const show = (blob: Blob, tab: Window | null) => {
      const url = URL.createObjectURL(new Blob([blob], { type: mime }));
      if (tab) {
        tab.location.href = url;
      } else {
        window.open(url, '_blank', 'noopener');
      }
      setTimeout(() => URL.revokeObjectURL(url), PREVIEW_REVOKE_DELAY_MS);
    };
    if (att.file) {
      show(att.file, null);
      return;
    }
    if (!(att.key || att.fileId)) {
      return;
    }
    const tab = window.open('', '_blank');
    if (tab) {
      tab.opener = null;
    }
    this.service.downloadFile(att.key, att.name, att.fileId).subscribe({
      next: (blob: Blob) => show(blob, tab),
      error: () => {
        tab?.close();
        this.toastService.error(this.translate.instant('goodsAttribute.message.downloadAttachmentError'));
      },
    });
  }

  removeFile(index: number): void {
    if (this.isView()) {
      return;
    }
    this.attachments.update((arr) => arr.filter((_, i) => i !== index));
    this.form.markAsDirty();
    this.cdr.markForCheck();
  }

  downloadAttachment(att: GoodsAttributeAttachment): void {
    if (att.file) {
      const url = window.URL.createObjectURL(att.file);
      const link = document.createElement('a');
      link.href = url;
      link.download = att.name;
      link.click();
      window.URL.revokeObjectURL(url);
      return;
    }
    const key = att.key;
    const fileId = att.fileId;
    if (key || fileId) {
      this.service.downloadFile(key, att.name, fileId).subscribe({
        next: (blob: Blob) => {
          const url = window.URL.createObjectURL(blob);
          const link = document.createElement('a');
          link.href = url;
          link.download = att.name;
          link.click();
          window.URL.revokeObjectURL(url);
        },
        error: () => {
          this.toastService.error(this.translate.instant('goodsAttribute.message.downloadAttachmentError'));
        },
      });
      return;
    }
    if (att.url) {
      window.open(att.url, '_blank');
    }
  }

  getFileIcon(fileName?: string): string {
    if (!fileName) {
      return 'pi pi-file text-gray-500';
    }
    const ext = fileName.split('.').pop()?.toLowerCase();
    switch (ext) {
      case 'pdf':
        return 'pi pi-file-pdf text-red-500';
      case 'doc':
      case 'docx':
        return 'pi pi-file-word text-blue-600';
      case 'xls':
      case 'xlsx':
      case 'csv':
        return 'pi pi-file-excel text-green-600';
      case 'png':
      case 'jpg':
      case 'jpeg':
      case 'gif':
      case 'webp':
        return 'pi pi-image text-purple-600';
      case 'zip':
      case 'rar':
      case '7z':
        return 'pi pi-box text-orange-500';
      default:
        return 'pi pi-file text-blue-500';
    }
  }

  formatFileSize(bytes?: number): string {
    if (!bytes) {
      return '';
    }
    if (bytes < 1024) {
      return `${bytes} B`;
    }
    if (bytes < 1024 * 1024) {
      return `${(bytes / 1024).toFixed(1)} KB`;
    }
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  handleCancel(): void {
    if (this.isView() || !this.form.dirty) {
      this.dialogRef.close(null);
      return;
    }

    // Confirm exit dialog (dirty check)
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('goodsAttribute.message.exitConfirmTitle'),
        description: this.translate.instant('goodsAttribute.message.exitConfirmDesc'),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (ref: DynamicDialogRef) => {
          ref.close(true);
          this.dialogRef.close(null);
        },
        closeHandler: (ref: DynamicDialogRef) => ref.close(false),
      })
      .subscribe();
  }

  private validateForm(): boolean {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      // Quy định chung #34: báo lỗi xong con trỏ về trường lỗi ĐẦU TIÊN.
      focusFirstInvalidControl(this.form, this.host.nativeElement);
      return false;
    }
    return true;
  }

  /**
   * Đưa con trỏ vào ô của lưới giá trị (dòng `index`, cột `cell`) — lỗi lưới chỉ báo bằng toast nên
   * đây là chỗ duy nhất cho người dùng biết dòng nào sai (Quy định chung #34). Ô tra theo
   * `data-value-cell` gắn trên template. Trả `false` nếu dòng không còn trên lưới.
   */
  private focusValueCell(index: number, cell: 'code' | 'label'): boolean {
    return focusElement(this.host.nativeElement.querySelector(`[data-value-cell="${index}-${cell}"]`));
  }

  private getValidatedValuelist(): GoodsAttributeValue[] | null {
    const kieuDuLieu = this.form.get('kieuDuLieu')?.value;
    if (!isValuelistDataType(kieuDuLieu)) {
      return [];
    }

    const rows = this.valuelistRows();
    // Chỉ số theo LƯỚI (kể cả dòng trống) để đưa con trỏ đúng dòng; `giaTriList` đã bỏ dòng trống.
    const cells = rows.map((r) => ({ code: (r.valueCode || '').trim(), label: (r.valueLabel || '').trim() }));
    const giaTriList: GoodsAttributeValue[] = rows
      .map((r, idx) => ({
        valueCode: (r.valueCode || '').trim(),
        valueLabel: (r.valueLabel || '').trim(),
        sortOrder: idx + 1,
        status: 1,
      }))
      .filter((x) => x.valueCode || x.valueLabel);

    if (giaTriList.length === 0) {
      this.toastService.error(this.translate.instant('goodsAttribute.validation.valueListRequired'));
      // Lưới chưa có dòng nào thì đưa con trỏ về nút "Thêm giá trị".
      if (!this.focusValueCell(0, 'code')) {
        focusElement(this.host.nativeElement.querySelector('.goods-attribute-form-dialog__add-value'));
      }
      return null;
    }

    // Dòng điền dở: có Mã mà thiếu Tên giá trị, hoặc ngược lại.
    const incomplete = cells.findIndex((x) => (x.code || x.label) && !(x.code && x.label));
    if (incomplete >= 0) {
      this.toastService.error(this.translate.instant('goodsAttribute.validation.valueListIncomplete'));
      this.focusValueCell(incomplete, cells[incomplete].code ? 'label' : 'code');
      return null;
    }

    // Mã giá trị trùng (không phân biệt hoa/thường) — con trỏ về dòng trùng THỨ HAI.
    const seenCodes = new Set<string>();
    const duplicate = cells.findIndex((x) => {
      const key = x.code.toUpperCase();
      if (!key) {
        return false;
      }
      if (seenCodes.has(key)) {
        return true;
      }
      seenCodes.add(key);
      return false;
    });
    if (duplicate >= 0) {
      this.toastService.error(this.translate.instant('goodsAttribute.validation.valueCodeDuplicate'));
      this.focusValueCell(duplicate, 'code');
      return null;
    }

    return giaTriList;
  }

  private buildPayload(giaTriList: GoodsAttributeValue[]): GoodsAttribute {
    const raw = this.form.getRawValue();
    const isNewRecord = this.mode() === 'add' || this.mode() === 'copy';
    const goodsCatId = raw.goodsCategoryId && Number(raw.goodsCategoryId) > 0 ? Number(raw.goodsCategoryId) : null;
    return {
      ...(!isNewRecord && this.editData?.id ? { id: this.editData.id } : {}),
      maThuocTinh: normalizeCode(raw.maThuocTinh),
      attributeCode: normalizeCode(raw.maThuocTinh),
      tenThuocTinh: (raw.tenThuocTinh || '').trim(),
      attributeName: (raw.tenThuocTinh || '').trim(),
      kieuDuLieu: raw.kieuDuLieu,
      dataType: raw.kieuDuLieu,
      donViDo: raw.donViDo?.trim() || '',
      measureUnit: raw.donViDo?.trim() || '',
      goodsCategoryId: goodsCatId,
      goodsId: raw.goodsId && Number(raw.goodsId) > 0 ? Number(raw.goodsId) : null,
      // Ô ẩn (loại hàng không phải Vật tư) hoặc "Tất cả" (value 0) ⇒ null. Không gửi `status`: tạo mới
      // backend mặc định Hiệu lực, sửa thì backend giữ nguyên trạng thái hiện có.
      specGoodsId: this.showSpec() && raw.specGoodsId && Number(raw.specGoodsId) > 0 ? Number(raw.specGoodsId) : null,
      moTa: raw.moTa?.trim() || '',
      description: raw.moTa?.trim() || '',
      batBuoc: !!raw.batBuoc,
      isRequired: raw.batBuoc ? 1 : 0,
      thuocTinhHeThong: !!raw.thuocTinhHeThong,
      isSystem: raw.thuocTinhHeThong ? 1 : 0,
      giaTri: giaTriList,
      values: giaTriList,
      fileDinhKem: this.attachments(),
    };
  }

  private uploadPendingFiles(): Observable<GoodsAttributeAttachment[]> {
    // Dòng thêm mà chưa chọn tệp thì không có gì để lưu.
    const currentList = this.attachments().filter((att) => att.file || att.key || att.fileId || att.documentId);
    if (currentList.length === 0) {
      return of([]);
    }

    const uploadTasks = currentList.map((att) => {
      if (att.file) {
        return this.service.uploadFile(att.file).pipe(
          map((res: any) => {
            const stored = res?.data || res;
            return {
              name: stored?.originalFilename || att.name,
              size: stored?.size || att.size,
              key: stored?.fullKey || stored?.key || '',
              contentType: stored?.contentType || '',
              url: stored?.url || '',
              content: att.content?.trim() || '',
            };
          }),
          catchError(() => {
            // Graceful fallback: keep metadata so save is not prevented
            return of({
              name: att.name,
              size: att.size,
              fileId: att.fileId,
              documentId: att.documentId,
              content: att.content?.trim() || '',
            });
          }),
        );
      }
      return of({
        name: att.name,
        size: att.size,
        key: att.key,
        url: att.url,
        contentType: att.contentType,
        fileId: att.fileId,
        documentId: att.documentId,
        content: att.content?.trim() || '',
      });
    });

    return forkJoin(uploadTasks);
  }

  handleSubmit(): void {
    if (this.isView()) {
      return;
    }

    if (!this.validateForm()) {
      return;
    }

    const giaTriList = this.getValidatedValuelist();
    if (giaTriList === null) {
      return;
    }

    this.submitting.set(true);

    this.uploadPendingFiles().subscribe({
      next: (uploadedAttachments) => {
        this.attachments.set(uploadedAttachments);
        const payload = this.buildPayload(giaTriList);
        payload.fileDinhKem = uploadedAttachments;

        const request =
          this.isEdit() && this.editData?.id ? this.service.update(payload) : this.service.create(payload);

        request.subscribe({
          next: (res) => {
            this.submitting.set(false);
            this.dialogRef.close(res);
          },
          error: (error: unknown) => {
            this.submitting.set(false);
            // Quy định chung #34: trùng mã thuộc tính — toast do interceptor hiện, con trỏ về ô Mã.
            // Chế độ Sửa khoá Mã nên lỗi này không xảy ra; `focusFormControl` bỏ qua ô disabled.
            if (isAlreadyExistsError(error)) {
              focusFormControl(this.host.nativeElement, 'maThuocTinh');
            }
          },
        });
      },
      error: () => {
        this.submitting.set(false);
        this.toastService.error(this.translate.instant('goodsAttribute.message.downloadAttachmentError'));
      },
    });
  }

  get dialogTitle(): string {
    if (this.isView()) {
      return this.translate.instant('goodsAttribute.form.viewTitle');
    }
    if (this.isEdit()) {
      return this.translate.instant('goodsAttribute.form.editTitle');
    }
    if (this.isCopy()) {
      return this.translate.instant('goodsAttribute.form.copyTitle') || 'Nhân bản thuộc tính hàng hóa';
    }
    return this.translate.instant('goodsAttribute.form.addTitle');
  }
}
