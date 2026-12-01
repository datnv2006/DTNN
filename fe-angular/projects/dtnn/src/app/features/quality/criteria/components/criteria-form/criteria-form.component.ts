import { CommonModule } from '@angular/common';
import {
  type AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  EventEmitter,
  Input,
  type OnInit,
  Output,
  type TemplateRef,
  ViewChild,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { type AbstractControl, FormBuilder, ReactiveFormsModule, type ValidationErrors, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmInputText,
  CmmMultiselectComponent,
  CmmSelectComponent,
  CmmTextDirective,
  type ColumnDefinition,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { QualityPageHeaderComponent } from '../../../shared/components/quality-page-header/quality-page-header.component';
import { fromApiDate, toApiDate } from '@utils/format-date';
import { focusFirstInvalidControl, focusFormControl } from '@utils/focus-form-field';
import { requiredNoWhitespace } from '@utils/required-no-whitespace.validator';
import { QUALITY_APPLY_SCOPE_OPTIONS, QUALITY_STATUS } from '../../../shared/constants/quality-common.const';
import type { QualityOption, QualityDialogResult } from '../../../shared/dto/quality-common.dto';
import { QualityOptionService } from '../../../shared/services/quality-option.service';
import { QualityFileDownloadService } from '../../../shared/services/quality-file-download.service';
import {
  QUALITY_BROKEN_RATE_OPTIONS,
  QUALITY_CRITERIA_MAX_LENGTH,
  QUALITY_DOMAIN_TYPE,
  QUALITY_PRESERVATION_METHOD_OPTIONS,
  brokenRateApplies,
  isExpiryBeforeEffective,
  riceTypeApplies,
  riceTypeOptions,
} from '../../constants/quality-criteria.const';
import type {
  QualityCriteriaAttachmentRow,
  QualityCriteriaFormData,
  QualityCriteriaItem,
  QualityCriteriaItemGridSink,
  QualityCriteriaSet,
  QualityCriteriaSetRequest,
} from '../../dto/quality-criteria.dto';
import { QUALITY_CRITERIA_ITEM_COLUMNS } from '../../pages/criteria-list/criteria-list.const';
import { QualityCriteriaFacade } from '../../quality-criteria.facade';
import { QualityCriteriaService } from '../../services/quality-criteria.service';

/**
 * TRANG thêm/sửa một **bộ chỉ tiêu** (prototype `#viewForm`). Trang XEM nằm ở
 * `CriteriaDetailComponent` — ở đây không có chế độ chỉ đọc.
 *
 * Hai vùng đúng tài liệu nghiệp vụ (`Danh-muc-chi-tieu-chat-luong.md` — Màn Thêm mới):
 *  1. **Bộ chỉ tiêu (cha)**: Thông tin bộ chỉ tiêu + Tài liệu đính kèm.
 *  2. **Chỉ tiêu con**: lưới chỉ tiêu của bộ, thêm/sửa qua popup một dòng. **Chỉ mở khi bộ cha đã
 *     lưu** (đã có id) — bản mới hiện gợi ý "lưu bộ chỉ tiêu trước".
 *
 * Một component dùng cho cả hai màn. Cờ `goodsTree` (cả hai màn từ md 21/10) khóa Mã/Loại hàng/Tên hàng theo node cây
 * và bỏ vùng chỉ tiêu con; khác biệt riêng của màn Chỉ tiêu kho gói trong cờ `warehouseScope` (ô Hình thức bảo quản).
 *
 * Ràng buộc động: Ngày hết hiệu lực → ô Trạng thái và phải ≥ Ngày hiệu lực; ở dạng không cây (cờ `goodsTree` tắt) còn
 * Loại hàng → nạp lại Tên hàng hóa (cascade) và Tên hàng hóa → có/không hiện Loại hạt → Tỉ lệ tấm.
 *
 * ⚠️ Điều kiện thóc/gạo suy từ TÊN HÀNG HÓA, không phải Loại hàng: cây danh mục để Gạo/Thóc ở cấp
 * mặt hàng, còn loại hàng chỉ tới mức "Lương thực" (xem `riceTypeApplies`).
 */
@Component({
  selector: 'dtnn-criteria-form',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmInputText,
    CmmSelectComponent,
    CmmMultiselectComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
    CDTNNTableModule,
    RowActionsComponent,
    QualityPageHeaderComponent,
  ],
  templateUrl: './criteria-form.component.html',
  styleUrl: './criteria-form.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CriteriaFormComponent implements OnInit, AfterViewInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(QualityCriteriaService);
  private readonly optionService = inject(QualityOptionService);
  private readonly fileDownload = inject(QualityFileDownloadService);
  private readonly facade = inject(QualityCriteriaFacade);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject(ElementRef<HTMLElement>);

  /** Dữ liệu màn truyền vào — chế độ, phạm vi (chất lượng/kho) và bản ghi đang sửa. */
  @Input({ required: true }) data!: QualityCriteriaFormData;

  /** Lưu xong — màn cha quay về danh sách và nạp lại bảng. */
  @Output() readonly saved = new EventEmitter<QualityDialogResult<QualityCriteriaSet>>();
  /** Bấm Hủy / Quay lại danh sách (đã qua bước hỏi xác nhận nếu có thay đổi). */
  @Output() readonly cancelled = new EventEmitter<void>();

  /** Input file ẩn của lưới đính kèm — mỗi lần bấm kẹp giấy sẽ nhớ dòng nào đang chọn. */
  @ViewChild('attachmentInput') attachmentInput?: ElementRef<HTMLInputElement>;
  private attachmentRowIndex = -1;

  @ViewChild('itemActionColTemplate', { static: true }) itemActionColTemplate!: TemplateRef<unknown>;

  editData?: QualityCriteriaSet;
  warehouseScope = false;
  /** Màn có cây Loại hàng → Tên hàng: Mã/Loại hàng/Tên hàng khoá theo node (md 12/10 màn kho, md 21/10 màn chất lượng hàng). */
  goodsTree = false;

  readonly isEdit = computed(() => this.data?.mode === 'edit');

  /** Thêm mới ở màn có cây: mã nội bộ do backend tự sinh (CTK-/CTH-000X), ô mã bị khóa. */
  autoCode(): boolean {
    return this.goodsTree && !this.isEdit();
  }

  // ----- Màn có cây: Mã / Loại hàng / Tên hàng KHOÁ theo node cây (md 12/10 và 21/10) --------------

  /** "Mã bộ chỉ tiêu" hiển thị = Mã hàng DTQG của tên hàng cấp cuối (sửa: theo bản ghi; bộ cũ chưa có hàng → mã nội bộ). */
  get lockedCode(): string {
    return this.data?.goodsNode?.goodsCode ?? this.editData?.goodsCode ?? this.editData?.criteriaCode ?? '';
  }

  get lockedCategoryName(): string {
    return this.data?.goodsNode?.categoryName ?? this.editData?.goodsCategoryName ?? '';
  }

  get lockedGoodsName(): string {
    return this.data?.goodsNode?.goodsName ?? this.editData?.goodsName ?? '';
  }

  /**
   * Văn bản pháp lý màn có cây là ô CHỈ ĐỌC, tự điền theo "Quy chuẩn, tiêu chuẩn" của Tên hàng hóa (md 21/10) — nạp ở
   * `loadLegalDoc`. Hàng chưa khai: Sửa giữ giá trị đã lưu (md), Thêm mới để trống cho placeholder giải thích.
   */
  readonly legalDocText = signal('');
  readonly title = computed(() => {
    const prefix = this.warehouseScope ? 'qualityCriteria.warehouseForm.' : 'qualityCriteria.form.';
    return `${prefix}${this.isEdit() ? 'editTitle' : 'addTitle'}`;
  });

  readonly maxLength = QUALITY_CRITERIA_MAX_LENGTH;
  readonly preservationMethodOptions = QUALITY_PRESERVATION_METHOD_OPTIONS;

  /** Điều kiện áp dụng / Tỉ lệ tấm — Danh mục dùng chung, rơi về mốc của prototype khi chưa khai. */
  readonly applyScopeOptions = signal<QualityOption<string>[]>(QUALITY_APPLY_SCOPE_OPTIONS);
  readonly brokenRateOptions = signal<QualityOption<string>[]>(QUALITY_BROKEN_RATE_OPTIONS);

  readonly submitting = signal(false);
  readonly goodsCategoryOptions = signal<QualityOption<number>[]>([]);
  readonly goodsOptions = signal<QualityOption<number>[]>([]);
  readonly loadingGoodsCategory = signal(true);
  readonly loadingGoods = signal(false);

  /** Cặp Loại hạt/Tỉ lệ tấm chỉ hiện với hàng thóc-gạo và chỉ ở màn Chỉ tiêu chất lượng. */
  readonly showRiceType = signal(false);
  readonly showBrokenRate = signal(false);
  /** Loại hạt đổ theo tên hàng đang chọn: "Gạo hạt ngắn/dài" hoặc "Thóc hạt ngắn/dài". */
  readonly riceTypeOptionList = signal<QualityOption[]>([]);

  /** Ngày hết hiệu lực đã qua = hết hiệu lực. Chỉ để HIỂN THỊ — backend tính lại lúc đọc. */
  readonly expiredPreview = signal(false);

  readonly attachments = signal<QualityCriteriaAttachmentRow[]>([]);
  /** Đính kèm người dùng xóa trong phiên này — chỉ thực sự xóa ở server khi bấm Lưu. */
  private readonly removedAttachmentIds: number[] = [];

  // ----- Vùng 2: Chỉ tiêu con -----------------------------------------------------------------

  readonly items = signal<QualityCriteriaItem[]>([]);
  readonly itemsLoading = signal(false);
  itemColumns: ColumnDefinition[][] = [];

  /** Chỉ thao tác được chỉ tiêu con khi bộ cha ĐÃ LƯU (có id) — đúng tài liệu nghiệp vụ. */
  readonly canManageItems = computed(() => this.isEdit() && !!this.editData?.id);

  /** Chỗ để facade ghi kết quả popup vào lưới của TRANG NÀY (panel dưới bảng có sink riêng). */
  private readonly itemsSink: QualityCriteriaItemGridSink = {
    items: () => this.items(),
    setItems: (rows) => this.items.set(rows),
    setLoading: (loading) => this.itemsLoading.set(loading),
  };

  /** Câu báo lỗi `expiryBeforeEffective` cho `cmmValidation` của ô Ngày hết hiệu lực (md: dưới ô). Tạo một lần, không dùng getter. */
  readonly expiryMessages: Record<string, string> = {
    expiryBeforeEffective: this.translate.instant('qualityCriteria.validation.expiryBeforeEffective'),
  };

  readonly form = this.fb.group({
    // Mã bộ chỉ tiêu là khóa nghiệp vụ: khóa lại khi sửa, mở khi thêm mới.
    criteriaCode: [
      '',
      [Validators.required, Validators.maxLength(QUALITY_CRITERIA_MAX_LENGTH.criteriaCode)],
    ],
    // md: "bỏ trống (tính cả chuỗi chỉ có khoảng trắng)" → báo dưới ô, không để backend báo bằng toast.
    criteriaSetName: [
      '',
      [requiredNoWhitespace, Validators.maxLength(QUALITY_CRITERIA_MAX_LENGTH.criteriaSetName)],
    ],
    goodsCategoryId: [null as number | null, Validators.required],
    goodsId: [null as number | null, Validators.required],
    preservationMethods: [[] as string[]],
    effectiveDate: [null as Date | null, Validators.required],
    // Ngày hết hiệu lực KHÔNG bắt buộc (md 12/10 và 21/10): trống = không có hạn, vẫn Hiệu lực; nếu nhập phải ≥ Ngày hiệu lực.
    expiryDate: [null as Date | null, (control: AbstractControl): ValidationErrors | null => this.expiryNotBeforeEffective(control)],
    applyScope: [null as string | null, Validators.required],
    riceType: [null as string | null],
    brokenRate: [null as string | null],
    legalDoc: [null as string | null, Validators.maxLength(QUALITY_CRITERIA_MAX_LENGTH.legalDoc)],
  });

  ngOnInit(): void {
    this.editData = this.data?.editData;
    this.warehouseScope = this.data?.warehouseScope ?? false;
    this.goodsTree = this.data?.goodsTree ?? false;

    this.itemColumns = QUALITY_CRITERIA_ITEM_COLUMNS({ action: this.itemActionColTemplate }, this.warehouseScope);
    if (this.goodsTree && !this.isEdit()) {
      // md: bảng đính kèm luôn có sẵn ít nhất 1 dòng (dòng trống không được lưu — xem `syncAttachmentsThenClose`).
      this.attachments.set([this.newAttachmentRow()]);
    }

    this.applyInitialData();
    this.setupListeners();
    this.loadGoodsCategories();
    this.loadDomainOptions();
    if (this.warehouseScope) {
      this.form.get('preservationMethods')?.addValidators(Validators.required);
    }
    if (this.goodsTree) {
      this.lockGoodsFields();
      this.loadLegalDoc();
    }
    if (this.autoCode()) {
      // Mã bộ chỉ tiêu TỰ SINH (CTK-/CTH-000X) khi lưu — md: "Mã hàng DTQG của node đang chọn, Text (khóa)".
      // Gửi mã rỗng để backend cấp số kế tiếp; bỏ `required` vì ô bị khóa thì người dùng không điền được.
      const codeControl = this.form.get('criteriaCode');
      codeControl?.clearValidators();
      codeControl?.disable({ emitEvent: false });
    }
    if (this.isEdit()) {
      // Mã là khóa nghiệp vụ — khóa khi sửa để không đổi khóa của bản ghi đã phát sinh dữ liệu.
      this.form.get('criteriaCode')?.disable({ emitEvent: false });
      if (this.editData?.id) {
        this.loadAttachments(this.editData.id);
        // Màn có cây không có bảng chỉ tiêu con trong form (thêm/sửa/xóa ở khung dưới danh sách) nên khỏi tải.
        if (!this.goodsTree) {
          this.loadItems(this.editData.id);
        }
      }
    }
  }

  /**
   * Khoá các ô theo md: Loại hàng + Tên hàng (theo node cây / bản ghi), Ngày hiệu lực (= ngày lưu), Văn bản pháp lý
   * (tự điền theo hàng, backend ghi).
   *
   * Khoá bằng `disable()` chứ không bỏ khỏi form: `getRawValue()` vẫn mang id để gửi khi lưu, còn control bị khoá
   * không tham gia `form.invalid` nên `required` của chúng không chặn nút Lưu.
   */
  private lockGoodsFields(): void {
    const node = this.data?.goodsNode;
    if (!this.isEdit() && node) {
      this.form.patchValue({ goodsCategoryId: node.categoryId, goodsId: node.goodsId }, { emitEvent: false });
    }
    for (const name of ['goodsCategoryId', 'goodsId', 'effectiveDate', 'legalDoc']) {
      this.form.get(name)?.disable({ emitEvent: false });
    }
  }

  private loadLegalDoc(): void {
    const saved = this.editData?.legalDoc ?? '';
    this.legalDocText.set(saved);
    const goodsId = this.data?.goodsNode?.goodsId ?? this.editData?.goodsId;
    if (goodsId == null) {
      return;
    }
    this.optionService
      .goodsLegalDoc(goodsId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((legalDoc) => this.legalDocText.set(legalDoc || saved));
  }

  /**
   * md: mở form con trỏ đặt ở ô nhập đầu tiên. Thêm mới — Mã bộ chỉ tiêu bị khoá (Mã hàng của node) nên con trỏ rơi
   * xuống Tên bộ chỉ tiêu; Sửa — đúng Tên bộ chỉ tiêu như md. `focusFormControl` tự bỏ qua ô disabled.
   */
  ngAfterViewInit(): void {
    const key = Object.keys(this.form.controls).find((name) => this.form.get(name)?.enabled);
    if (key) {
      focusFormControl(this.host.nativeElement, key);
    }
  }

  private loadGoodsCategories(): void {
    this.loadingGoodsCategory.set(true);
    this.optionService
      .goodsCategories()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (options) => {
          this.goodsCategoryOptions.set(options);
          this.loadingGoodsCategory.set(false);
        },
        error: () => {
          this.goodsCategoryOptions.set([]);
          this.loadingGoodsCategory.set(false);
        },
      });
  }

  /**
   * Hai danh mục dùng chung của form — `domainOptions()` đã tự rơi về mốc mặc định khi lỗi.
   * Văn bản pháp lý là ô nhập tự do (theo prototype), không nạp danh mục QCVN-TCVN.
   */
  private loadDomainOptions(): void {
    this.optionService
      .domainOptions(QUALITY_DOMAIN_TYPE.APPLY_SCOPE, QUALITY_APPLY_SCOPE_OPTIONS)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((options) => this.applyScopeOptions.set(options));
    this.optionService
      .domainOptions(QUALITY_DOMAIN_TYPE.BROKEN_RATE, QUALITY_BROKEN_RATE_OPTIONS)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((options) => this.brokenRateOptions.set(options));
  }

  private setupListeners(): void {
    // Đổi Loại hàng thì nạp lại Tên hàng hóa và bỏ giá trị cũ — mặt hàng cũ không còn thuộc loại mới.
    this.form
      .get('goodsCategoryId')
      ?.valueChanges.pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((value) => {
        this.form.get('goodsId')?.setValue(null, { emitEvent: false });
        this.loadGoods(value);
        this.refreshRiceTypeVisibility();
      });

    this.form
      .get('goodsId')
      ?.valueChanges.pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.refreshRiceTypeVisibility());

    this.form
      .get('riceType')
      ?.valueChanges.pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.refreshBrokenRateVisibility());

    this.form
      .get('expiryDate')
      ?.valueChanges.pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((value) => this.refreshStatusPreview(value));
  }

  private loadGoods(goodsCategoryId?: number | null): void {
    if (goodsCategoryId == null) {
      this.goodsOptions.set([]);
      return;
    }
    this.loadingGoods.set(true);
    this.optionService
      .goodsOptions(goodsCategoryId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (options) => {
          this.goodsOptions.set(options);
          this.loadingGoods.set(false);
          // Danh sách về sau khi form đã có sẵn `goodsId` (chế độ sửa) — tính lại Loại hạt theo tên.
          this.refreshRiceTypeVisibility();
        },
        error: () => {
          this.goodsOptions.set([]);
          this.loadingGoods.set(false);
        },
      });
  }

  /** Tên mặt hàng đang chọn — nguồn quyết định có hỏi Loại hạt/Tỉ lệ tấm hay không. */
  private currentGoodsName(): string {
    const id = this.form.getRawValue().goodsId;
    return this.goodsOptions().find((option) => option.value === id)?.label ?? this.editData?.goodsName ?? '';
  }

  private refreshRiceTypeVisibility(): void {
    // Màn có cây không nhập Loại hạt/Tỉ lệ tấm (md form không có hai ô này); giá trị đã lưu của bộ cũ được giữ khi lưu.
    if (this.goodsTree) {
      this.showRiceType.set(false);
      this.showBrokenRate.set(false);
      return;
    }
    const goodsName = this.currentGoodsName();
    const applies = riceTypeApplies(goodsName);
    this.showRiceType.set(applies);
    this.riceTypeOptionList.set(riceTypeOptions(goodsName));

    const riceTypeControl = this.form.get('riceType');
    if (!applies) {
      riceTypeControl?.setValue(null, { emitEvent: false });
      riceTypeControl?.clearValidators();
      riceTypeControl?.updateValueAndValidity({ emitEvent: false });
      this.showBrokenRate.set(false);
      this.clearBrokenRate();
      return;
    }
    // Prototype đánh dấu * và chặn lưu khi để trống (validateForm) — ràng buộc theo ĐÚNG lúc ô hiện.
    riceTypeControl?.setValidators(Validators.required);
    riceTypeControl?.updateValueAndValidity({ emitEvent: false });
    this.refreshBrokenRateVisibility();
  }

  private refreshBrokenRateVisibility(): void {
    const applies = this.showRiceType() && brokenRateApplies(this.currentGoodsName());
    this.showBrokenRate.set(applies);
    const control = this.form.get('brokenRate');
    if (!applies) {
      this.clearBrokenRate();
      return;
    }
    control?.setValidators(Validators.required);
    control?.updateValueAndValidity({ emitEvent: false });
  }

  private clearBrokenRate(): void {
    const control = this.form.get('brokenRate');
    control?.setValue(null, { emitEvent: false });
    control?.clearValidators();
    control?.updateValueAndValidity({ emitEvent: false });
  }

  /** Trạng thái hiển thị suy từ Ngày hết hiệu lực, giống `computeTrangThai()` của prototype. */
  private refreshStatusPreview(expiryDate?: Date | null): void {
    if (!expiryDate) {
      this.expiredPreview.set(false);
      return;
    }
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    this.expiredPreview.set(expiryDate < today);
  }

  private applyInitialData(): void {
    const data = this.editData;
    if (!data) {
      // Thêm mới: prototype điền sẵn Ngày hiệu lực = hôm nay.
      this.form.patchValue({ effectiveDate: new Date() }, { emitEvent: false });
      return;
    }
    this.form.patchValue(
      {
        criteriaCode: data.criteriaCode,
        criteriaSetName: data.criteriaSetName,
        goodsCategoryId: data.goodsCategoryId ?? null,
        preservationMethods: data.preservationMethods ?? [],
        effectiveDate: fromApiDate(data.effectiveDate),
        expiryDate: fromApiDate(data.expiryDate),
        applyScope: data.applyScope ?? null,
        riceType: data.riceType ?? null,
        brokenRate: data.brokenRate ?? null,
        legalDoc: data.legalDoc ?? null,
      },
      { emitEvent: false },
    );
    // Đặt sau patchValue vì listener của goodsCategoryId sẽ xóa trắng ô này.
    if (data.goodsCategoryId != null) {
      this.loadGoods(data.goodsCategoryId);
    }
    this.form.get('goodsId')?.setValue(data.goodsId ?? null, { emitEvent: false });
    this.refreshRiceTypeVisibility();
    this.refreshStatusPreview(fromApiDate(data.expiryDate));
  }

  // ----- Chỉ tiêu con (vùng 2) -----------------------------------------------------------------

  private loadItems(criteriaSetId: number): void {
    this.itemsLoading.set(true);
    this.service
      .items(criteriaSetId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => {
          this.items.set(rows);
          this.itemsLoading.set(false);
        },
        error: () => {
          this.items.set([]);
          this.itemsLoading.set(false);
        },
      });
  }

  handleAddItem(): void {
    if (this.editData?.id) {
      this.facade.editItem(this.editData, this.itemsSink, 'add');
    }
  }

  handleEditItem(row: QualityCriteriaItem): void {
    if (this.editData?.id) {
      this.facade.editItem(this.editData, this.itemsSink, 'edit', row);
    }
  }

  handleDeleteItem(row: QualityCriteriaItem): void {
    if (this.editData?.id) {
      this.facade.removeItem(this.editData, this.itemsSink, row);
    }
  }

  // ----- Tài liệu đính kèm ---------------------------------------------------------------------

  private loadAttachments(criteriaSetId: number): void {
    this.service
      .attachments(criteriaSetId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => this.attachments.set(rows.length ? rows : [this.newAttachmentRow()]),
        error: () => this.attachments.set([this.newAttachmentRow()]),
      });
  }

  private newAttachmentRow(): QualityCriteriaAttachmentRow {
    return { key: `ATT-NEW-${Date.now()}-${crypto.getRandomValues(new Uint32Array(2)).join('-')}`, description: '', fileName: '' };
  }

  handleAddAttachment(): void {
    this.attachments.update((rows) => [...rows, this.newAttachmentRow()]);
  }

  handleRemoveAttachment(index: number): void {
    const row = this.attachments()[index];
    if (row?.documentId) {
      // Chỉ ghi nhận; xóa thật khi bấm Lưu để bấm Hủy không làm mất tệp trên server.
      this.removedAttachmentIds.push(row.documentId);
    }
    this.attachments.update((rows) => rows.filter((_, i) => i !== index));
  }

  handleAttachmentDescription(index: number, value: string): void {
    this.attachments.update((rows) =>
      rows.map((row, i) => (i === index ? { ...row, description: value } : row)),
    );
  }

  handlePickAttachmentFile(index: number): void {
    this.attachmentRowIndex = index;
    this.attachmentInput?.nativeElement.click();
  }

  handleAttachmentFilePicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file && this.attachmentRowIndex >= 0) {
      const index = this.attachmentRowIndex;
      this.attachments.update((rows) =>
        rows.map((row, i) => (i === index ? { ...row, file, fileName: file.name } : row)),
      );
    }
    input.value = '';
    this.attachmentRowIndex = -1;
  }

  openFile(event: Event, fileId?: number | null, fileName?: string | null): void {
    this.fileDownload.open(fileId, fileName, event);
  }

  /** Dòng đã lưu trên server thì không cho thay tệp — xóa dòng rồi thêm lại cho rõ ràng. */
  isAttachmentLocked(row: QualityCriteriaAttachmentRow): boolean {
    return !!row.documentId;
  }

  // ----- Lưu -----------------------------------------------------------------------------------

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      // md: "con trỏ và trang cuộn tới trường lỗi đầu tiên" — `focus()` tự cuộn tới ô.
      focusFirstInvalidControl(this.form, this.host.nativeElement);
      return;
    }

    const raw = this.form.getRawValue();
    const payload: QualityCriteriaSetRequest = {
      id: this.isEdit() ? this.editData?.id : undefined,
      criteriaCode: raw.criteriaCode ?? '',
      criteriaSetName: raw.criteriaSetName ?? '',
      criteriaGroup: this.data?.criteriaGroup ?? null,
      goodsCategoryId: raw.goodsCategoryId ?? null,
      goodsId: raw.goodsId ?? null,
      warehouseTypeId: this.editData?.warehouseTypeId ?? null,
      applyScope: raw.applyScope ?? null,
      riceType: this.riceTypeToSave(raw.riceType),
      brokenRate: this.brokenRateToSave(raw.brokenRate),
      effectiveDate: toApiDate(raw.effectiveDate),
      expiryDate: toApiDate(raw.expiryDate),
      legalDoc: raw.legalDoc ?? null,
      // Form không có ô Ghi chú (prototype cũng không) — mang nguyên giá trị cũ để bản cập nhật
      // không xóa trắng ghi chú người dùng đã nhập từ nơi khác.
      note: this.editData?.note ?? null,
      preservationMethods: this.warehouseScope ? (raw.preservationMethods ?? []) : [],
    };

    this.submitting.set(true);
    this.service.save(payload).subscribe({
      next: (record) => this.syncAttachmentsThenClose(record),
      // AppInterceptor đã hiện toast lỗi từ backend — component không hiện thêm để tránh 2 toast.
      error: () => this.submitting.set(false),
    });
  }

  /**
   * Màn có cây không có ô Loại hạt/Tỉ lệ tấm: mang nguyên giá trị đã lưu của bộ cũ để bản cập nhật không xóa chúng.
   * Màn không cây: chỉ gửi khi ô đang hiện.
   */
  private riceTypeToSave(value: string | null): string | null {
    if (this.goodsTree) {
      return this.editData?.riceType ?? null;
    }
    return this.showRiceType() ? (value ?? null) : null;
  }

  private brokenRateToSave(value: string | null): string | null {
    if (this.goodsTree) {
      return this.editData?.brokenRate ?? null;
    }
    return this.showBrokenRate() ? (value ?? null) : null;
  }

  /**
   * Ngày hết hiệu lực nhập thì phải ≥ Ngày hiệu lực (md); để trống hoặc chưa có Ngày hiệu lực thì không kiểm.
   *
   * `this.form?.` là CỐ Ý: `FormControl` chạy validator ngay trong constructor, lúc `form` còn đang được dựng nên chưa
   * gán — bỏ dấu `?` là lỗi "Cannot read properties of undefined" khi mở form.
   */
  private expiryNotBeforeEffective(control: AbstractControl): ValidationErrors | null {
    return isExpiryBeforeEffective(this.form?.get('effectiveDate')?.value, control.value)
      ? { expiryBeforeEffective: true }
      : null;
  }

  /**
   * Lưu đính kèm SAU khi bộ chỉ tiêu đã có id.
   *
   * Backend không nhận file kèm bản ghi trong một nhịp (phải upload ra DOCUMENT rồi link), nên màn
   * thêm mới bắt buộc phải lưu phần thông tin chung trước.
   */
  private syncAttachmentsThenClose(record: QualityCriteriaSet): void {
    const rows = this.attachments().filter((row) => row.file || row.description.trim());
    if (!(rows.length || this.removedAttachmentIds.length)) {
      this.finishSave(record);
      return;
    }
    this.service.syncAttachments(record.id, rows, this.removedAttachmentIds).subscribe({
      next: () => this.finishSave(record),
      // Phần thông tin chung đã lưu xong — vẫn đóng trang, lỗi đính kèm đã có toast riêng.
      error: () => this.finishSave(record),
    });
  }

  private finishSave(record: QualityCriteriaSet): void {
    this.submitting.set(false);
    this.saved.emit({ record, savedMode: this.isEdit() ? 'edit' : 'add' });
  }

  // ----- Hủy -----------------------------------------------------------------------------------

  /**
   * Hủy / Quay lại: KHÔNG lưu và KHÔNG hỏi xác nhận (md 12/10 và 21/10: "Không lưu, không hỏi xác nhận; quay lại nơi mở
   * form") — việc quay về Xem hay danh sách do màn cha quyết.
   */
  handleCancel(): void {
    this.cancelled.emit();
  }

  get statusLabelKey(): string {
    return this.expiredPreview() ? 'common.inactive' : 'common.active';
  }

  get activeStatus(): number {
    return QUALITY_STATUS.ACTIVE;
  }
}
