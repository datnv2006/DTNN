import { CommonModule } from '@angular/common';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  signal,
  type OnInit,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { FormBuilder, ReactiveFormsModule, Validators, type ValidatorFn } from '@angular/forms';

import {
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextareaDirective,
  CmmTextDirective,
  CmmTreeSelectComponent,
  ValidationDirective,
  ValidationErrorComponent,
} from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { QualityFileDownloadService } from '@features/quality/shared/services/quality-file-download.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { focusElement, focusFirstInvalidControl } from '@utils/focus-form-field';
import { formatDate, fromApiDate, toApiDate } from '@utils/format-date';
import { formatNumber } from '@utils/format-number';
import type { TreeNode } from 'primeng/api';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { catchError, distinctUntilChanged, finalize, forkJoin, of, switchMap, tap } from 'rxjs';
import { AmountInputDirective } from '../../directives/ministry-opening-stock-amount-input.directive';
import {
  MINISTRY_OPENING_STOCK_ATTACHMENT_ACCEPT,
  MINISTRY_OPENING_STOCK_ATTACHMENT_DESC_MAX_LENGTH,
  MINISTRY_OPENING_STOCK_MAX_AMOUNT,
  MINISTRY_OPENING_STOCK_NOTE_MAX_LENGTH,
} from '../../constants/ministry-opening-stock.const';
import type {
  OpeningStockAttachmentRow,
  OpeningStockDto,
  OpeningStockFormDialogData,
  OpeningStockOption,
  OpeningStockWarehouseNode,
} from '../../dto/ministry-opening-stock.dto';
import { MinistryOpeningStockAttachmentService } from '../../services/ministry-opening-stock-attachment.service';
import { MinistryOpeningStockOptionService } from '../../services/ministry-opening-stock-option.service';
import { MinistryOpeningStockService } from '../../services/ministry-opening-stock.service';
import {
  findWarehouseTreeNode,
  toCodeNameLabel,
  toWarehouseTreeNodes,
} from '../../utils/ministry-opening-stock.util';

let attachmentSeq = 0;

/** Popup Thêm mới / Cập nhật / Chi tiết **Tồn kho ban đầu của Bộ/Ngành**. */
@Component({
  selector: 'dtnn-ministry-opening-stock-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmButtonComponent,
    CmmSelectComponent,
    CmmTreeSelectComponent,
    CmmDatepickerComponent,
    AmountInputDirective,
    CmmInputText,
    CmmTextareaDirective,
    ValidationDirective,
    ValidationErrorComponent,
  ],
  templateUrl: './ministry-opening-stock-form-dialog.component.html',
  styleUrl: './ministry-opening-stock-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MinistryOpeningStockFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly service = inject(MinistryOpeningStockService);
  private readonly optionService = inject(MinistryOpeningStockOptionService);
  private readonly attachmentService = inject(MinistryOpeningStockAttachmentService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly translate = inject(TranslateService);
  private readonly fileDownload = inject(QualityFileDownloadService);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly data = inject(DynamicDialogConfig).data as OpeningStockFormDialogData;

  @ViewChild('attachmentInput') attachmentInput?: ElementRef<HTMLInputElement>;
  private attachmentRowIndex = -1;

  readonly mode = this.data.mode;
  readonly isView = this.mode === 'view';
  readonly isEdit = this.mode === 'edit';
  readonly record: OpeningStockDto | undefined = this.data.record;
  readonly ministryOptions = this.data.ministryOptions;

  readonly title = this.resolveTitle();

  /**
   * Ngày chốt ngoài [hôm nay − N, hôm nay] ⇒ lỗi `dateRange`. KHÔNG đặt minDate/maxDate cho datepicker: PrimeNG tự xóa
   * ngày gõ tay nằm ngoài khoảng nên người dùng mất giá trị và chỉ thấy "Vui lòng nhập".
   */
  private readonly openingDateRangeValidator: ValidatorFn = (control) => {
    const value = control.value as Date | null;
    if (!(value instanceof Date) || Number.isNaN(value.getTime())) {
      return null;
    }
    const day = new Date(value.getFullYear(), value.getMonth(), value.getDate()).getTime();
    const from = new Date(this.minDate.getFullYear(), this.minDate.getMonth(), this.minDate.getDate()).getTime();
    const to = new Date(this.maxDate.getFullYear(), this.maxDate.getMonth(), this.maxDate.getDate()).getTime();
    return day < from || day > to ? { dateRange: true } : null;
  };

  get openingDateMessages(): Record<string, string> {
    const pad = (n: number): string => String(n).padStart(2, '0');
    const fmt = (d: Date): string => `${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()}`;
    return {
      dateRange: this.translate.instant('ministryOpeningStock.validation.dateRange', {
        from: fmt(this.minDate),
        to: fmt(this.maxDate),
      }),
    };
  }

  /** Câu lỗi tiếng Việt cho Số tồn kho / Đơn giá (không có thì hiện khóa thô `VALIDATION.min`). */
  get qtyMessages(): Record<string, string> {
    return this.amountMessages('ministryOpeningStock.field.qty');
  }

  get unitPriceMessages(): Record<string, string> {
    return this.amountMessages('ministryOpeningStock.field.unitPrice');
  }

  private amountMessages(fieldKey: string): Record<string, string> {
    const field = this.translate.instant(fieldKey);
    return {
      min: this.translate.instant('ministryOpeningStock.validation.amountMin', { field }),
      max: this.translate.instant('ministryOpeningStock.validation.amountMax', {
        field,
        max: MINISTRY_OPENING_STOCK_MAX_AMOUNT.toLocaleString('vi-VN'),
      }),
    };
  }

  readonly noteMaxLength = MINISTRY_OPENING_STOCK_NOTE_MAX_LENGTH;
  readonly attachmentDescMaxLength = MINISTRY_OPENING_STOCK_ATTACHMENT_DESC_MAX_LENGTH;
  readonly attachmentAccept = MINISTRY_OPENING_STOCK_ATTACHMENT_ACCEPT;

  /** Thời điểm chốt chỉ được trong [hôm nay − N, hôm nay]. */
  readonly maxDate = new Date();
  readonly minDate = (() => {
    const date = new Date();
    date.setDate(date.getDate() - this.data.params.dateRangeDays);
    return date;
  })();

  readonly submitting = signal(false);
  readonly goodsCategoryOptions = signal<OpeningStockOption[]>([]);
  readonly goodsOptions = signal<OpeningStockOption[]>([]);
  readonly goodsCategoryLoading = signal(false);
  readonly goodsLoading = signal(false);
  /** Giá trị = Số tồn kho × Đơn giá (BE cũng tính lại khi Lưu). */
  readonly totalValue = signal<string>('');
  /** Đơn vị tính của Tên hàng đang chọn — tự điền khi chọn hàng (Thêm mới) / lấy từ bản ghi (Sửa, Xem). */
  readonly selectedUom = signal<string>('');
  /** Tên ĐVT do BE trả; rỗng thì template tra theo mã. */
  readonly selectedUomName = signal<string>('');

  /** Cây Kho dự trữ của Bộ đang chọn + nút đang chọn (ô chọn cây không có ControlValueAccessor nên nối tay). */
  readonly warehouseNodes = signal<TreeNode[]>([]);
  readonly warehouseNode = signal<TreeNode | null>(null);

  readonly attachments = signal<OpeningStockAttachmentRow[]>([]);
  private readonly removedAttachmentIds: number[] = [];
  private attachmentsChanged = false;

  private warehouseTree: OpeningStockWarehouseNode[] = [];

  readonly form = this.fb.group({
    ministryId: [null as number | null, Validators.required],
    openingDate: [null as Date | null, [Validators.required, this.openingDateRangeValidator]],
    goodsCategoryId: [null as number | null, Validators.required],
    goodsId: [null as number | null, Validators.required],
    qty: [
      null as number | null,
      [Validators.required, Validators.min(1), Validators.max(MINISTRY_OPENING_STOCK_MAX_AMOUNT)],
    ],
    unitPrice: [
      null as number | null,
      [Validators.required, Validators.min(1), Validators.max(MINISTRY_OPENING_STOCK_MAX_AMOUNT)],
    ],
    warehouseId: [null as number | null, Validators.required],
    note: ['', Validators.maxLength(MINISTRY_OPENING_STOCK_NOTE_MAX_LENGTH)],
  });

  constructor() {
    // Md: "Con trỏ đặt sẵn khi mở form".
    afterNextRender(() => {
      if (!this.isView) {
        focusElement(this.host.nativeElement.querySelector('form'));
      }
    });
  }

  private resolveTitle(): string {
    const titles: Record<string, string> = {
      edit: 'ministryOpeningStock.form.editTitle',
      view: 'ministryOpeningStock.form.viewTitle',
    };
    return titles[this.mode] ?? 'ministryOpeningStock.form.addTitle';
  }

  ngOnInit(): void {
    this.form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.updateTotalValue());
    // Số tồn kho / Đơn giá: báo lỗi ngay khi gõ (không chờ rời ô) — valueChanges chỉ phát khi người dùng nhập.
    for (const control of [this.form.controls.qty, this.form.controls.unitPrice]) {
      control.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => control.markAsTouched());
    }

    this.optionService
      .warehouseTree()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (roots) => {
          this.warehouseTree = roots;
          this.initialize();
        },
      });
  }

  // ------------------------------------------------------------------ Kho dự trữ (ô chọn cây)

  /** Tên hàng đang khóa (chưa chọn Danh mục) và trống — control disabled không chạy validator nên tự xét. */
  get goodsMissing(): boolean {
    const goods = this.form.controls.goodsId;
    return goods.disabled && !goods.value;
  }

  get goodsMissingShown(): boolean {
    return this.goodsMissing && this.form.controls.goodsId.touched;
  }

  get warehouseInvalid(): boolean {
    const control = this.form.controls.warehouseId;
    return control.invalid && control.touched;
  }

  onWarehouseSelected(node: TreeNode | TreeNode[] | null | undefined): void {
    const selected = Array.isArray(node) ? (node[0] ?? null) : (node ?? null);
    this.warehouseNode.set(selected);
    const control = this.form.controls.warehouseId;
    control.setValue(typeof selected?.data === 'number' ? selected.data : null);
    control.markAsDirty();
    control.markAsTouched();
  }

  // ------------------------------------------------------------------ File đính kèm

  handleAddAttachment(): void {
    this.attachments.update((rows) => [...rows, this.newAttachmentRow()]);
    this.attachmentsChanged = true;
  }

  handleRemoveAttachment(index: number): void {
    const row = this.attachments()[index];
    if (row?.documentId) {
      this.removedAttachmentIds.push(row.documentId);
    }
    this.attachments.update((rows) => rows.filter((_, i) => i !== index));
    this.attachmentsChanged = true;
  }

  handleAttachmentDescription(index: number, value: string): void {
    this.attachments.update((rows) => rows.map((row, i) => (i === index ? { ...row, description: value } : row)));
    this.attachmentsChanged = true;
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
      this.attachmentsChanged = true;
    }
    input.value = '';
    this.attachmentRowIndex = -1;
  }

  openFile(event: Event, fileId?: number | null, fileName?: string | null): void {
    this.fileDownload.open(fileId, fileName, event);
  }

  /** Dòng đã lưu trên server thì không thay tệp — xóa dòng rồi thêm lại. */
  isAttachmentLocked(row: OpeningStockAttachmentRow): boolean {
    return !!row.documentId;
  }

  displayDateTime(value?: string | null): string {
    return formatDate(value ?? null, true);
  }

  // ------------------------------------------------------------------ lưu / hủy

  handleSubmit(): void {
    if (this.isView || this.submitting()) {
      return;
    }
    if (this.form.invalid || this.goodsMissing) {
      // Md: viền đỏ + "Vui lòng nhập: {tên trường}", con trỏ về trường lỗi đầu tiên.
      this.form.markAllAsTouched();
      if (!focusFirstInvalidControl(this.form, this.host.nativeElement)) {
        focusElement(this.host.nativeElement.querySelector('.opening-stock-form-dialog__tree'));
      }
      return;
    }
    const raw = this.form.getRawValue();
    const payload: OpeningStockDto = {
      id: this.record?.id ?? null,
      ministryId: raw.ministryId,
      openingDate: toApiDate(raw.openingDate),
      goodsCategoryId: raw.goodsCategoryId,
      goodsId: raw.goodsId,
      qty: raw.qty,
      unitPrice: raw.unitPrice,
      warehouseId: raw.warehouseId,
      note: raw.note?.trim() || null,
    };
    this.submitting.set(true);
    const request$ = this.isEdit ? this.service.update(payload) : this.service.create(payload);
    request$
      .pipe(
        // File đính kèm gắn SAU khi bản ghi đã có id (BE không nhận file kèm bản ghi trong 1 nhịp).
        switchMap((saved) =>
          this.attachmentService
            .sync(saved.id ?? 0, this.attachments().filter((row) => row.file || row.description.trim()), this.removedAttachmentIds)
            .pipe(
              catchError(() => {
                this.feedback.showWarning('ministryOpeningStock.message.attachmentFailed');
                return of(null);
              }),
              switchMap(() => of(saved)),
            ),
        ),
        finalize(() => this.submitting.set(false)),
      )
      // Lỗi HTTP khi lưu do interceptor toàn cục hiện toast; popup giữ nguyên để người dùng sửa tiếp.
      .subscribe({ next: (saved) => this.dialogRef.close({ ...saved, isEdit: this.isEdit }) });
  }

  /** Có thay đổi chưa lưu → hỏi "Xác nhận thoát"; chưa đổi → đóng ngay. */
  handleCancel(): void {
    if (!this.isView && (this.form.dirty || this.attachmentsChanged)) {
      // Md: modal "Xác nhận thoát" — chữ và nút theo màn mẫu: [Quay lại] · [Thoát].
      this.feedback.confirm({
        titleKey: 'ministryOpeningStock.confirmExit.title',
        descriptionKey: 'ministryOpeningStock.confirmExit.description',
        btnCancelLabel: 'common.back',
        btnConfirmLabel: 'common.exit',
        onConfirm: () => this.dialogRef.close(null),
      });
      return;
    }
    this.dialogRef.close(null);
  }

  // ------------------------------------------------------------------ khởi tạo / cascade

  /** Nạp options theo Bộ/Danh mục của bản ghi (Sửa/Xem) rồi mới đổ giá trị, tránh ô chọn hiện trống. */
  private initialize(): void {
    const record = this.record;
    if (!record) {
      this.initializeForAdd();
      return;
    }

    this.warehouseNodes.set(toWarehouseTreeNodes(this.warehouseTree, record.ministryId));
    forkJoin({
      categories: this.optionService.goodsCategories(record.ministryId, true).pipe(catchError(() => of([] as OpeningStockOption[]))),
      goods: this.optionService
        .goods(record.goodsCategoryId ?? null, record.ministryId, true)
        .pipe(catchError(() => of([] as OpeningStockOption[]))),
      attachments: record.id
        ? this.attachmentService.attachments(record.id).pipe(catchError(() => of([] as OpeningStockAttachmentRow[])))
        : of([] as OpeningStockAttachmentRow[]),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(({ categories, goods, attachments }) => {
        const categoryOptions = [...categories];
        const categoryLabel = toCodeNameLabel(record.goodsCategoryCode, record.goodsCategoryName);
        if (
          record.goodsCategoryId != null &&
          categoryLabel !== '—' &&
          !categoryOptions.some((option) => option.value === record.goodsCategoryId)
        ) {
          categoryOptions.unshift({ value: record.goodsCategoryId, label: categoryLabel });
        }

        const goodsOptions = [...goods];
        const goodsLabel = toCodeNameLabel(record.goodsCode, record.goodsName);
        if (
          record.goodsId != null &&
          goodsLabel !== '—' &&
          !goodsOptions.some((option) => option.value === record.goodsId)
        ) {
          goodsOptions.unshift({ value: record.goodsId, label: goodsLabel });
        }

        this.goodsCategoryOptions.set(categoryOptions);
        this.goodsOptions.set(goodsOptions);
        this.attachments.set(attachments.length || this.isView ? attachments : [this.newAttachmentRow()]);
        this.form.patchValue(
          {
            ministryId: record.ministryId ?? null,
            openingDate: fromApiDate(record.openingDate),
            goodsCategoryId: record.goodsCategoryId ?? null,
            goodsId: record.goodsId ?? null,
            qty: record.qty ?? null,
            unitPrice: record.unitPrice ?? null,
            warehouseId: record.warehouseId ?? null,
            note: record.note ?? '',
          },
          { emitEvent: false },
        );
        this.warehouseNode.set(findWarehouseTreeNode(this.warehouseNodes(), record.warehouseId));
        this.selectedUom.set(record.uom ?? '');
        this.selectedUomName.set(record.uomName ?? '');
        this.updateTotalValue();
        if (this.isView) {
          this.form.disable({ emitEvent: false });
        } else {
          this.watchSelections();
        }
      });
  }

  /** Thêm mới: chọn sẵn Bộ đang lọc ở danh sách, nạp luôn Danh mục hàng + cây Kho của Bộ đó. */
  private initializeForAdd(): void {
    this.attachments.set([this.newAttachmentRow()]);
    // Md: Tên hàng chỉ cho chọn SAU khi đã chọn Danh mục hàng DTQG — lúc đầu khóa.
    this.form.controls.goodsId.disable({ emitEvent: false });
    const ministryId = this.data.defaultMinistryId ?? null;
    if (ministryId == null) {
      this.watchSelections();
      return;
    }
    this.form.controls.ministryId.setValue(ministryId, { emitEvent: false });
    this.warehouseNodes.set(toWarehouseTreeNodes(this.warehouseTree, ministryId));
    this.goodsCategoryLoading.set(true);
    this.optionService
      .goodsCategories(ministryId, true)
      .pipe(
        catchError(() => of([] as OpeningStockOption[])),
        finalize(() => this.goodsCategoryLoading.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((options) => this.goodsCategoryOptions.set(options));
    this.watchSelections();
  }

  /**
   * Đổi Bộ ⇒ nạp lại Danh mục hàng + dựng lại cây Kho của Bộ, xóa Danh mục/Tên hàng/Kho cũ.
   * Đổi Danh mục ⇒ nạp lại Tên hàng. Danh mục / Tên hàng / Kho chỉ hiện lựa chọn sau khi đã chọn mức cha.
   */
  private watchSelections(): void {
    const { ministryId, goodsCategoryId, goodsId, warehouseId } = this.form.controls;

    ministryId.valueChanges
      .pipe(
        distinctUntilChanged(),
        tap((id) => {
          goodsCategoryId.reset(null, { emitEvent: false });
          goodsId.reset(null, { emitEvent: false });
          goodsId.disable({ emitEvent: false });
          this.selectedUom.set('');
          this.selectedUomName.set('');
          warehouseId.reset(null, { emitEvent: false });
          this.goodsCategoryOptions.set([]);
          this.goodsOptions.set([]);
          this.warehouseNode.set(null);
          this.warehouseNodes.set(toWarehouseTreeNodes(this.warehouseTree, id));
        }),
        switchMap((id) => {
          if (id == null) {
            return of([] as OpeningStockOption[]);
          }
          this.goodsCategoryLoading.set(true);
          return this.optionService.goodsCategories(id, true).pipe(
            catchError(() => of([] as OpeningStockOption[])),
            finalize(() => this.goodsCategoryLoading.set(false)),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((options) => this.goodsCategoryOptions.set(options));

    goodsCategoryId.valueChanges
      .pipe(
        distinctUntilChanged(),
        tap((id) => {
          goodsId.reset(null, { emitEvent: false });
          this.selectedUom.set('');
          this.selectedUomName.set('');
          // Chọn Danh mục ⇒ mở Tên hàng; bỏ chọn ⇒ khóa lại.
          if (id == null) {
            goodsId.disable({ emitEvent: false });
          } else {
            goodsId.enable({ emitEvent: false });
          }
          this.goodsOptions.set([]);
        }),
        switchMap((id) => {
          if (id == null) {
            return of([] as OpeningStockOption[]);
          }
          this.goodsLoading.set(true);
          return this.optionService.goods(id, ministryId.value, true).pipe(
            catchError(() => of([] as OpeningStockOption[])),
            finalize(() => this.goodsLoading.set(false)),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((options) => this.goodsOptions.set(options));

    // Chọn Tên hàng ⇒ tự điền Đơn vị tính theo hàng (GOODS.UOM).
    goodsId.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((id) => {
        const goods = this.goodsOptions().find((option) => option.value === id);
        this.selectedUom.set(goods?.uom ?? '');
        this.selectedUomName.set(goods?.uomName ?? '');
      });
  }

  private newAttachmentRow(): OpeningStockAttachmentRow {
    attachmentSeq += 1;
    return { key: `NEW-${attachmentSeq}`, description: '', fileName: '', file: null };
  }

  private updateTotalValue(): void {
    const { qty, unitPrice } = this.form.getRawValue();
    this.totalValue.set(qty != null && unitPrice != null ? formatNumber(qty * unitPrice, 0) : '');
  }
}
