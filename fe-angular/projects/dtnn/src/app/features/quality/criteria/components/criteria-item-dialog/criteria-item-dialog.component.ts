import { CommonModule } from '@angular/common';
import {
  type AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  type OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { focusFirstInvalidControl, focusFormControl } from '@utils/focus-form-field';
import type { QualityDialogMode, QualityOption } from '../../../shared/dto/quality-common.dto';
import {
  QUALITY_CRITERIA_MAX_LENGTH,
  QUALITY_ITEM_SECTION_OPTIONS,
  QUALITY_WAREHOUSE_ITEM_SECTION_OPTIONS,
  criteriaDisplayCode,
  indicatorTypeLabelOf,
  resolveIndicatorTypeCode,
  withIndicatorTypeOption,
} from '../../constants/quality-criteria.const';
import type { QualityCriteriaItem, QualityCriteriaItemDialogData } from '../../dto/quality-criteria.dto';

const DIALOG_TITLE_KEYS: Record<QualityDialogMode, string> = {
  add: 'qualityCriteria.itemForm.addTitle',
  edit: 'qualityCriteria.itemForm.editTitle',
  view: 'qualityCriteria.itemForm.viewTitle',
  copy: 'qualityCriteria.itemForm.addTitle',
};

/** Màn Yêu cầu về nhà kho gọi dòng con là "yêu cầu về nhà kho": "Thêm yêu cầu về nhà kho" / "Chỉnh sửa yêu cầu về nhà kho". */
const WAREHOUSE_DIALOG_TITLE_KEYS: Record<QualityDialogMode, string> = {
  add: 'qualityCriteria.warehouseItemForm.addTitle',
  edit: 'qualityCriteria.warehouseItemForm.editTitle',
  view: 'qualityCriteria.warehouseItemForm.viewTitle',
  copy: 'qualityCriteria.warehouseItemForm.addTitle',
};

/**
 * Dialog thêm/sửa MỘT dòng chỉ tiêu trong bộ.
 *
 * Không gọi API: dialog chỉ trả dòng đã nhập về facade, facade gộp vào lưới rồi lưu cả tập bằng
 * `PUT /sets/{id}/items` một lần. Lý do: backend thay nguyên tập nên lưu lẻ từng dòng sẽ khiến
 * dòng vừa xóa vẫn còn lại trong DB (xem `QualityCriteriaService.saveItems`).
 *
 * ⚠️ KHÔNG `inject()` service khai ở route (`QualityOptionService`…): PrimeNG `DialogService` dựng
 * dialog bằng injector GỐC nên sẽ ném `NullInjectorError` và popup không hiện — đó là lỗi "bấm
 * Thêm mới không thấy gì" ngày 2026-09-14. Mọi danh mục dialog cần đều nhận qua `dialogData`.
 *
 * Ô "Tiêu chuẩn áp dụng" là combobox CHỈ tìm-và-chọn từ danh mục QCVN-TCVN, lưu khóa
 * `REGULATION_TYPE_ID` — DB không có cột chữ (`REGULATION_TEXT` đã bỏ). Muốn có giá trị như
 * "Cảm quan" thì khai vào danh mục QCVN-TCVN, không gõ tay ở đây.
 *
 * Ô "Đơn vị" chỉ có ở màn Chỉ tiêu chất lượng — chỉ tiêu kho không đo bằng đơn vị (theo prototype
 * `Danh-muc-chi-tieu-kho/index.html`, form dòng chỉ tiêu không có ô này).
 */
@Component({
  selector: 'dtnn-criteria-item-dialog',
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
  templateUrl: './criteria-item-dialog.component.html',
  styleUrl: './criteria-item-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CriteriaItemDialogComponent implements OnInit, AfterViewInit {
  private readonly fb = inject(FormBuilder);
  private readonly host = inject(ElementRef<HTMLElement>);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  /** `providedIn: 'root'` nên inject được trong dialog dựng bằng injector gốc (khác service khai ở route). */
  private readonly commonDialog = inject(CommonDialogService);

  private readonly dialogData = this.dialogConfig.data as QualityCriteriaItemDialogData | undefined;
  private readonly initialMode: QualityDialogMode = this.dialogData?.mode ?? 'add';
  /** Mã đã dùng trong bộ (đã upper-case) — nguồn cho validator chặn trùng. */
  private readonly usedItemCodes = this.dialogData?.usedItemCodes ?? [];

  readonly mode = signal<QualityDialogMode>(this.initialMode);
  readonly editData = this.dialogData?.editData;
  readonly criteriaSet = this.dialogData?.criteriaSet;
  readonly warehouseScope = this.dialogData?.warehouseScope ?? false;

  readonly isView = computed(() => this.mode() === 'view');
  readonly title = computed(() => (this.warehouseScope ? WAREHOUSE_DIALOG_TITLE_KEYS : DIALOG_TITLE_KEYS)[this.mode()]);
  /** Mã bộ hiện ở khối ngữ cảnh: Mã hàng DTQG của tên hàng (md 12/10 và 21/10). */
  readonly criteriaDisplayCode = this.criteriaSet ? criteriaDisplayCode(this.criteriaSet) : '';

  readonly maxLength = QUALITY_CRITERIA_MAX_LENGTH;

  /**
   * Câu báo lỗi `duplicated` cho `cmmValidation` của ô Mã chỉ tiêu.
   *
   * Không truyền thì directive không biết mã lỗi tự đặt này và in câu dự phòng "Mã chỉ tiêu không
   * hợp lệ" — cộng thêm dòng tự vẽ trước đây thành 2 dòng lỗi chồng nhau. Tạo một lần (không dùng
   * getter) để change detection không dựng object mới mỗi vòng.
   */
  readonly itemCodeMessages: Record<string, string> = {
    duplicated: this.translate.instant('qualityCriteria.validation.itemCodeDuplicated'),
  };

  /** Loại chỉ tiêu dự phòng theo màn, dùng khi facade không truyền được danh mục. */
  private readonly fallbackSectionOptions: QualityOption<string>[] = this.warehouseScope
    ? QUALITY_WAREHOUSE_ITEM_SECTION_OPTIONS
    : QUALITY_ITEM_SECTION_OPTIONS;

  private readonly baseSectionOptions: QualityOption<string>[] = this.dialogData?.sectionOptions?.length
    ? this.dialogData.sectionOptions
    : this.fallbackSectionOptions;

  /** Mã Loại chỉ tiêu của dòng đang sửa — `sectionType` đã lưu, không có thì suy từ `sectionTitle`. */
  private readonly editSectionCode: string | null = this.editData
    ? resolveIndicatorTypeCode(this.baseSectionOptions, this.editData.sectionType, this.editData.sectionTitle)
    : null;

  /**
   * Loại chỉ tiêu (cả 2 màn) — facade nạp từ Danh mục dùng chung `INDICATOR_TYPE`; thiếu thì dùng giá trị
   * dự phòng theo màn. `value` = MÃ danh mục; mã của dòng cũ không còn trong danh mục thì nối thêm option
   * để ô vẫn hiện được giá trị đang lưu.
   */
  readonly sectionOptions: QualityOption<string>[] = withIndicatorTypeOption(
    this.baseSectionOptions,
    this.editSectionCode,
    this.editData?.sectionTitle,
  );

  /** Tiêu chuẩn áp dụng — danh mục QCVN-TCVN, value là `REGULATION_TYPE_ID`. */
  readonly regulationOptions: QualityOption<number>[] = this.dialogData?.regulationOptions ?? [];

  /**
   * Đơn vị — danh mục dùng chung `UNIT` (md 21/10), value = ký hiệu vì `UOM` lưu chữ. Đơn vị đã lưu của dòng đang sửa mà
   * không còn trong danh mục (hoặc danh mục lỗi/rỗng) được nối thêm để ô vẫn hiện và lưu lại đúng giá trị cũ (md: "vẫn
   * giữ giá trị đã lưu"). `withIndicatorTypeOption` là hàm nối-option-nếu-thiếu dùng chung, không riêng cho Loại chỉ tiêu.
   */
  readonly uomOptions: QualityOption<string>[] = withIndicatorTypeOption(
    this.dialogData?.uomOptions ?? [],
    this.editData?.uom,
    this.editData?.uom,
  );

  readonly form = this.fb.group({
    // Khóa chọn của ô Loại chỉ tiêu: MÃ danh mục (kho) hoặc nhãn (chất lượng) — xem `sectionOptions`.
    sectionKey: [
      { value: null as string | null, disabled: this.initialMode === 'view' },
      [Validators.required, Validators.maxLength(QUALITY_CRITERIA_MAX_LENGTH.sectionTitle)],
    ],
    itemCode: [
      { value: '', disabled: this.initialMode === 'view' },
      [
        Validators.required,
        Validators.maxLength(QUALITY_CRITERIA_MAX_LENGTH.itemCode),
        (control: AbstractControl): ValidationErrors | null => this.duplicateItemCode(control),
      ],
    ],
    name: [
      { value: '', disabled: this.initialMode === 'view' },
      [Validators.required, Validators.maxLength(QUALITY_CRITERIA_MAX_LENGTH.itemName)],
    ],
    requirement: [
      { value: '', disabled: this.initialMode === 'view' },
      Validators.maxLength(QUALITY_CRITERIA_MAX_LENGTH.requirement),
    ],
    uom: [
      { value: null as string | null, disabled: this.initialMode === 'view' },
      Validators.maxLength(QUALITY_CRITERIA_MAX_LENGTH.uom),
    ],
    regulationTypeId: [{ value: null as number | null, disabled: this.initialMode === 'view' }],
  });

  ngOnInit(): void {
    const data = this.editData;
    if (data) {
      this.form.patchValue({
        sectionKey: this.editSectionCode,
        itemCode: data.itemCode ?? '',
        name: data.name ?? '',
        requirement: data.requirement ?? '',
        uom: data.uom ?? null,
        regulationTypeId: data.regulationTypeId ?? null,
      });
    }
  }

  /** md: "Mở popup con trỏ đặt ở ô" Loại chỉ tiêu — ô đầu tiên của form; chế độ Xem không có ô nào bật. */
  ngAfterViewInit(): void {
    if (!this.isView()) {
      focusFormControl(this.host.nativeElement, 'sectionKey');
    }
  }

  /**
   * Mã chỉ tiêu KHÔNG được trùng trong cùng một bộ (chú thích cột `ITEM_CODE`).
   *
   * Chặn ngay trên form thay vì đợi backend: cả lưới được lưu trong một request, backend từ chối là
   * người dùng mất luôn thao tác vừa rồi mà không biết dòng nào hỏng.
   */
  private duplicateItemCode(control: AbstractControl): ValidationErrors | null {
    const value = String(control.value ?? '')
      .trim()
      .toUpperCase();
    if (!value) {
      return null;
    }
    return this.usedItemCodes.includes(value) ? { duplicated: true } : null;
  }

  private showDuplicateCodePopup(code: string): void {
    this.commonDialog
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('qualityCriteria.message.duplicateTitle'),
        description: this.translate.instant('qualityCriteria.message.duplicateDesc', { code }),
        iconType: DIALOG_ICON_ENUM.WARNING,
        // md: popup "Thông báo" chỉ có nút Đóng — bỏ `btnCancelLabel` là dialog ẩn nút Hủy.
        btnConfirmLabel: 'common.close',
        submitHandler: (ref: DynamicDialogRef) => ref.close(true),
        closeHandler: (ref: DynamicDialogRef) => ref.close(false),
      })
      .subscribe();
  }

  handleSubmit(): void {
    if (this.isView()) {
      return;
    }
    // md: Mã chỉ tiêu trùng trong bộ → POPUP thông báo (ngoài dòng báo dưới ô), không lưu.
    if (this.form.controls.itemCode.hasError('duplicated')) {
      this.form.markAllAsTouched();
      this.showDuplicateCodePopup(String(this.form.controls.itemCode.value ?? '').trim());
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      // md: "con trỏ về trường lỗi đầu tiên".
      focusFirstInvalidControl(this.form, this.host.nativeElement);
      return;
    }
    const raw = this.form.getRawValue();
    const regulationTypeId = raw.regulationTypeId ?? null;
    // Ô chọn MÃ danh mục → `sectionType` = mã, `sectionTitle` = nhãn của mã (đúng cột INDICATOR_TYPE /
    // SECTION_TITLE, anh Hà 06/10 — áp cho cả Chỉ tiêu chất lượng lẫn Chỉ tiêu kho).
    const sectionType = raw.sectionKey ?? null;
    const sectionTitle = indicatorTypeLabelOf(this.sectionOptions, raw.sectionKey) ?? null;
    const record: QualityCriteriaItem = {
      ...this.editData,
      id: this.editData?.id,
      criteriaSetId: this.criteriaSet?.id,
      sectionTitle,
      sectionType,
      itemCode: raw.itemCode ?? null,
      name: raw.name ?? '',
      requirement: raw.requirement ?? null,
      uom: this.warehouseScope ? null : (raw.uom ?? null),
      regulationTypeId,
      // Nhãn để lưới hiện ngay, service sẽ tra lại khi lưu xong.
      regulationName:
        regulationTypeId != null
          ? (this.regulationOptions.find((o) => o.value === regulationTypeId)?.label ?? null)
          : null,
      // Không nhập trên form — giữ nguyên giá trị cũ của dòng, không ghi đè.
      testMethod: this.editData?.testMethod ?? null,
    };
    this.dialogRef.close({ record, savedMode: this.mode() });
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }
}
