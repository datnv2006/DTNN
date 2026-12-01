import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  computed,
  ElementRef,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmInputnumberComponent,
  CmmInputText,
  CmmSelectComponent,
  CmmTextareaDirective,
  CmmTextDirective,
  CmmTreeSelectComponent,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { focusFirstInvalidControl, focusFormControl } from '@utils/focus-form-field';
import { fromApiDate, toApiDate } from '@utils/format-date';
import { formatNumber } from '@utils/format-number';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { TreeNode } from 'primeng/api';
import { MinistryCascade } from '../../ministry-cascade';
import { calcAmount, dateWindow, dateWindowValidator, extensionOf, positiveValidator } from '../../ministry-form.util';
import { findWarehouseNode, toCodeOptions } from '../../ministry-options';
import {
  MINISTRY_ATTACHMENT_EXTENSIONS,
  MINISTRY_ATTACHMENT_MAX_BYTES,
  MINISTRY_NOTE_MAX_LENGTH,
  MINISTRY_NUMBER_MAX,
} from '../../ministry.const';
import type { MinistryFormMode, MinistryRecord, MinistryRequest } from '../../ministry.dto';
import type { MinistryFacadeBase } from '../../ministry.facade';
import {
  MinistryAttachmentTableComponent,
  type MinistryAttachmentRow,
  newAttachmentRow,
} from '../ministry-attachment-table/ministry-attachment-table.component';

export interface MinistryFormDialogData {
  facade: MinistryFacadeBase;
  mode: MinistryFormMode;
  id?: number;
  /** Bộ đang lọc ở danh sách (`Tất cả` → Bộ mặc định) — chọn sẵn khi Thêm mới. */
  defaultMinistryCode: string;
}

const TITLE_KEYS = { create: 'form.addTitle', edit: 'form.editTitle', view: 'form.viewTitle' } as const;

/**
 * Popup Thêm mới / Sửa / Xem — dùng chung cho Nhập và Xuất (nhãn theo `facade.config.i18n`).
 * Thứ tự trường theo md: Bộ/Ngành · Ngày · Loại · Danh mục hàng DTQG · Tên hàng · Đơn vị tính ·
 * Số lượng · Đơn giá · Giá trị · Kho dự trữ (ô chọn cây) · Ghi chú · File đính kèm.
 * Mọi lời gọi BE đi qua facade (Rule §3).
 */
@Component({
  selector: 'cdtnn-ministry-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmTextareaDirective,
    CmmButtonComponent,
    CmmTextDirective,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmInputnumberComponent,
    CmmTreeSelectComponent,
    ValidationDirective,
    MinistryAttachmentTableComponent,
  ],
  templateUrl: './ministry-form-dialog.component.html',
  styleUrl: './ministry-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MinistryFormDialogComponent implements OnInit, AfterViewInit {
  private readonly fb = inject(FormBuilder);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly translate = inject(TranslateService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);
  /** `close()` gốc — mọi lối đóng có chủ đích (Lưu xong, đã xác nhận thoát) gọi cái này, khỏi bị hỏi lại. */
  private readonly closeImmediately = this.dialogRef.close.bind(this.dialogRef);
  private readonly data = inject(DynamicDialogConfig).data as MinistryFormDialogData;

  readonly facade = this.data.facade;
  readonly i18n = this.facade.config.i18n;
  readonly mode = this.data.mode;
  readonly isView = this.mode === 'view';
  readonly title = `${this.i18n}.${TITLE_KEYS[this.mode]}`;

  readonly noteMax = MINISTRY_NOTE_MAX_LENGTH;
  readonly numberMax = MINISTRY_NUMBER_MAX;
  readonly cascade = new MinistryCascade(this.facade, false);
  readonly submitting = signal(false);
  readonly loading = signal(false);
  /** Dòng đang tải tệp — giữ THAM CHIẾU dòng, không giữ chỉ số (xoá dòng khi đang tải làm chỉ số trượt). */
  readonly uploadingRow = signal<MinistryAttachmentRow | null>(null);

  readonly ministryOptions = computed(() => toCodeOptions(this.facade.ministries()));
  readonly methodOptions = computed(() => toCodeOptions(this.facade.methods()));
  /** Ngày hợp lệ [hôm nay − N, hôm nay]; N lấy từ tham số hệ thống (mặc định 7 tới khi tải xong). */
  readonly dateRange = computed(() => dateWindow(this.facade.params().validDays));

  /** Giá trị = SL × ĐG — chỉ hiển thị (ô chữ khoá, cùng kiểu với Đơn vị tính). */
  readonly amountText = signal('');

  private readonly warehouseId = signal<number | null>(null);
  /** Nút kho đang chọn của ô chọn cây — suy từ `warehouseId` + cây hiện có để Sửa/Xem hiện đúng kho đã lưu. */
  readonly warehouseNode = computed(() => findWarehouseNode(this.cascade.warehouseTree(), this.warehouseId()));

  readonly form = this.fb.group({
    ministryCode: ['', [Validators.required]],
    date: [null as Date | null, [Validators.required, dateWindowValidator(() => this.windowForValidator())]],
    method: ['', [Validators.required]],
    goodsCategoryId: [{ value: null as number | null, disabled: true }, [Validators.required]],
    goodsId: [{ value: null as number | null, disabled: true }, [Validators.required]],
    uom: [{ value: '', disabled: true }],
    qty: [null as number | null, [Validators.required, positiveValidator]],
    unitPrice: [null as number | null, [Validators.required, positiveValidator]],
    warehouseId: [{ value: null as number | null, disabled: true }, [Validators.required]],
    note: ['', [Validators.maxLength(MINISTRY_NOTE_MAX_LENGTH)]],
    files: this.fb.array<MinistryAttachmentRow>([]),
  });

  get fileRows(): FormArray<MinistryAttachmentRow> {
    return this.form.controls.files;
  }

  private windowForValidator() {
    return { ...this.dateRange(), days: this.facade.params().validDays };
  }

  constructor() {
    const c = this.form.controls;
    c.ministryCode.valueChanges.pipe(takeUntilDestroyed()).subscribe((code) => this.onMinistryChange(code));
    c.goodsCategoryId.valueChanges.pipe(takeUntilDestroyed()).subscribe((id) => this.onCategoryChange(id));
    c.goodsId.valueChanges.pipe(takeUntilDestroyed()).subscribe((id) => this.onGoodsChange(id));
    c.qty.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => this.recalcAmount());
    c.unitPrice.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => this.recalcAmount());
  }

  ngOnInit(): void {
    this.installUnsavedChangesGuard();
    if (this.data.id !== undefined) {
      this.loading.set(true);
      this.facade.getRecord(this.data.id).subscribe({
        next: (record) => {
          this.patchFrom(record);
          this.loading.set(false);
        },
        error: () => this.loading.set(false),
      });
    } else {
      this.form.controls.ministryCode.setValue(this.data.defaultMinistryCode);
      this.form.markAsPristine();
    }
    if (this.isView) {
      this.form.disable({ emitEvent: false });
    }
  }

  ngAfterViewInit(): void {
    if (!this.isView) {
      focusFormControl(this.host.nativeElement, 'ministryCode');
    }
  }

  // ---- Chuỗi phụ thuộc: con bị khoá khi cha trống, đổi cha thì xoá con ----

  private setEnabled(name: 'goodsCategoryId' | 'goodsId' | 'warehouseId', enabled: boolean): void {
    const control = this.form.controls[name];
    if (this.isView || control.enabled === enabled) {
      return;
    }
    if (enabled) {
      control.enable({ emitEvent: false });
    } else {
      control.disable({ emitEvent: false });
    }
  }

  private onMinistryChange(code: string | null): void {
    this.form.patchValue({ goodsCategoryId: null, goodsId: null, uom: '', warehouseId: null }, { emitEvent: false });
    this.warehouseId.set(null);
    this.setEnabled('goodsCategoryId', !!code);
    this.setEnabled('warehouseId', !!code);
    this.setEnabled('goodsId', false);
    this.cascade.loadMinistry(code || null);
  }

  private onCategoryChange(categoryId: number | null): void {
    this.form.patchValue({ goodsId: null, uom: '' }, { emitEvent: false });
    this.setEnabled('goodsId', categoryId !== null);
    this.cascade.loadGoods(categoryId, this.form.controls.ministryCode.value);
  }

  private onGoodsChange(goodsId: number | null): void {
    const goods = this.cascade.goods().find((o) => o.value === goodsId);
    this.form.patchValue({ uom: goods?.uom ?? '' }, { emitEvent: false });
  }

  private recalcAmount(): void {
    const { qty, unitPrice } = this.form.getRawValue();
    this.amountText.set(formatNumber(calcAmount(qty, unitPrice)));
  }

  handleWarehouseSelected(value: TreeNode<number> | TreeNode<number>[] | null): void {
    const node = Array.isArray(value) ? (value[0] ?? null) : value;
    const control = this.form.controls.warehouseId;
    control.setValue(node?.data ?? null);
    control.markAsDirty();
    control.markAsTouched();
    this.warehouseId.set(node?.data ?? null);
  }

  private patchFrom(record: MinistryRecord): void {
    this.form.patchValue(
      {
        ministryCode: record.ministryCode,
        date: fromApiDate(record.date),
        method: record.method,
        goodsCategoryId: record.goodsCategoryId,
        goodsId: record.goodsId,
        uom: record.uom,
        qty: record.qty,
        unitPrice: record.unitPrice,
        warehouseId: record.warehouseId,
        note: record.note ?? '',
      },
      { emitEvent: false },
    );
    this.amountText.set(formatNumber(record.amount));
    this.warehouseId.set(record.warehouseId);
    this.fileRows.clear({ emitEvent: false });
    for (const f of record.files) {
      this.fileRows.push(
        newAttachmentRow({ content: f.content, documentId: f.documentId, fileId: f.fileId, fileName: f.fileName }),
        { emitEvent: false },
      );
    }
    this.setEnabled('goodsCategoryId', true);
    this.setEnabled('goodsId', record.goodsCategoryId !== null);
    this.setEnabled('warehouseId', true);
    this.cascade.loadMinistry(record.ministryCode);
    this.cascade.loadGoods(record.goodsCategoryId, record.ministryCode);
    this.form.markAsPristine();
    // Xem: khoá SAU khi nạp xong — dòng file vừa push là control mới, chưa bị khoá.
    if (this.isView) {
      this.form.disable({ emitEvent: false });
    }
  }

  // ---- File đính kèm ----

  addFileRow(): void {
    this.fileRows.push(newAttachmentRow());
    this.form.markAsDirty();
  }

  removeFileRow(index: number): void {
    this.fileRows.removeAt(index);
    this.form.markAsDirty();
  }

  handleFileSelected(event: { index: number; file: File }): void {
    const { index, file } = event;
    if (!MINISTRY_ATTACHMENT_EXTENSIONS.includes(extensionOf(file.name))) {
      this.feedback.showLocalError(`${this.i18n}.message.attachmentWrongType`);
      return;
    }
    if (file.size > MINISTRY_ATTACHMENT_MAX_BYTES) {
      this.feedback.showLocalError(`${this.i18n}.message.attachmentTooBig`);
      return;
    }
    const row = this.fileRows.at(index);
    if (!row) {
      return;
    }
    this.uploadingRow.set(row);
    this.facade.uploadDocument(file).subscribe({
      next: ({ documentId }) => {
        this.uploadingRow.set(null);
        // Dòng đã bị xoá trong lúc tải thì patch vào control đã gỡ — vô hại, không rơi sang dòng khác.
        row.patchValue({ documentId, fileId: null, fileName: file.name });
        this.form.markAsDirty();
      },
      error: () => this.uploadingRow.set(null),
    });
  }

  downloadFile(index: number): void {
    const row = this.fileRows.at(index)?.getRawValue();
    if (row) {
      this.facade.downloadAttachment({ fileId: row.fileId, fileName: row.fileName });
    }
  }

  // ---- Đóng / Lưu ----

  /** Chặn đóng khi còn dữ liệu dở (cả ESC và bấm ra nền) — hỏi `Xác nhận thoát` trước. */
  private installUnsavedChangesGuard(): void {
    this.dialogRef.close = (result?: unknown) => {
      if (this.isView || !this.form.dirty) {
        this.closeImmediately(result);
        return;
      }
      this.dialogService
        .openDialog(DialogConfirmComponent, {
          title: this.translate.instant(`${this.i18n}.message.exitConfirmTitle`),
          description: this.translate.instant(`${this.i18n}.message.exitConfirmDesc`),
          iconType: DIALOG_ICON_ENUM.WARNING,
          btnCancelLabel: 'common.cancel',
          btnConfirmLabel: 'common.confirm',
          submitHandler: (ref: DynamicDialogRef) => {
            ref.close(true);
            this.closeImmediately(result);
          },
          closeHandler: (ref: DynamicDialogRef) => ref.close(false),
        })
        .subscribe();
    };
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  private buildRequest(): MinistryRequest {
    const raw = this.form.getRawValue();
    return {
      ministryCode: raw.ministryCode ?? '',
      date: toApiDate(raw.date) ?? '',
      method: raw.method ?? '',
      goodsCategoryId: raw.goodsCategoryId as number,
      goodsId: raw.goodsId as number,
      qty: Number(raw.qty),
      unitPrice: Number(raw.unitPrice),
      warehouseId: raw.warehouseId as number,
      note: raw.note?.trim() || null,
      files: raw.files
        .filter((f) => f.documentId !== null)
        .map((f) => ({ documentId: f.documentId as number, content: f.content.trim() || null })),
    };
  }

  handleSubmit(): void {
    if (this.isView || this.loading() || this.submitting()) {
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      focusFirstInvalidControl(this.form, this.host.nativeElement);
      return;
    }
    const body = this.buildRequest();
    this.submitting.set(true);
    this.facade.save(this.mode, this.data.id, body).subscribe({
      next: () => {
        this.submitting.set(false);
        // Lưu xong form vẫn `dirty` — phải đóng thẳng, không thì bị hỏi "Xác nhận thoát".
        this.closeImmediately({ savedMode: this.mode === 'edit' ? 'edit' : 'create', ministryCode: body.ministryCode });
      },
      // Lỗi nghiệp vụ của BE (vượt tồn kho, quá hạn M ngày…) hiện bằng toast của interceptor.
      error: () => this.submitting.set(false),
    });
  }
}
