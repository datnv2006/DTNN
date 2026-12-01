import { CommonModule } from "@angular/common";
import { AfterViewInit, ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from "@angular/core";
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidatorFn, Validators } from "@angular/forms";
import { CmmButtonComponent, CmmDatepickerComponent, CmmHeadingDirective, CmmInputnumberComponent, CmmInputText, CmmSelectComponent, CmmTextareaDirective, CmmTextDirective, CommonDialogService, DIALOG_ICON_ENUM, DialogConfirmComponent, ValidationDirective } from "@cdtnn-core/ui";
import { TranslatePipe, TranslateService } from "@ngx-translate/core";
import { StrategicService } from "../services/strategic.service";
import { DynamicDialogConfig, DynamicDialogRef } from "primeng/dynamicdialog";
import { CrudFeedbackService } from "../../../../../../../log/src/app/core/services/crud-feedback.service";
import { StrategicDialogMode, StrategicFormDialogData, StrategicRequest } from "../dto/strategic.dto";
import { STRATEGIC_MAX_LENGTH, STRATEGIC_STATUS } from "../constants/strategic.const";

/** Tiêu đề popup theo chế độ  */
const DIALOG_TITLE_KEYS = {
  add: 'strategic.form.addTitle',
  edit: 'strategic.form.editTitle',
  view: 'strategic.form.viewTitle',
  copy: 'strategic.form.copyTitle',
} as const;

/** kiểm tra ngày bắt đầu phải < ngày kết thúc */
const startingToAfterStartingFrom = (): ValidatorFn => (control: AbstractControl) => {
  const startingFrom = control.parent?.get('startingFrom')?.value as Date | null;
  const startingTo = control.value as Date | null;

  if (!startingFrom || !startingTo) {
    return null;
  }

  return startingFrom.getTime() <= startingTo.getTime() ? null : { dateOrder: true };
};

@Component({
  selector: 'cdtnn-strategic-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmInputnumberComponent,
    CmmTextareaDirective,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
  ],
  templateUrl: './strategic-form-dialog.component.html',
  styleUrl: './strategic-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StrategicFormDialogComponent implements OnInit, AfterViewInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(StrategicService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);
  private readonly feedback = inject(CrudFeedbackService);

  private readonly firstFocusableFieldIds = ['strategic-code', 'strategic-name'];

  private readonly dialogData = this.dialogConfig.data as StrategicFormDialogData | undefined;

  private readonly initialMode: StrategicDialogMode = this.dialogData?.mode ?? 'add';

    readonly mode = signal<StrategicDialogMode>(this.initialMode);
    readonly editData = this.dialogData?.editData;
    readonly isEdit = computed(() => this.mode() === 'edit');
    /** Chế độ xem: toàn form readonly . */
    readonly isView = computed(() => this.mode() === 'view');

    readonly maxLength = STRATEGIC_MAX_LENGTH;
    readonly submitting = signal(false);
    
    readonly categoryCodeOptions = signal<{ label: string; value: number }[]>([]);
    readonly goodsOptions = signal<{ label: string; value: number,code: string }[]>([]);
    readonly responsibleUnitOptions = signal<{ label: string; value: number }[]>([]);
    readonly selectedCategoryName = signal('');
    // Tiêu đề của đơn vị phụ trách (kg hoặc cái)
    readonly reserveTargetUnit = computed(() => {
      const categoryName = this.selectedCategoryName();
      if (!categoryName) {
        return '';
      }
      if (categoryName.startsWith('Vật tư')) {
        return 'cái';
      }
      return 'kg';
    });
    
    readonly loadingCategoryCode = signal(true);
    readonly loadingGoods = signal(true);
    readonly loadingResponsibleUnit = signal(true);

    readonly title = computed(() => DIALOG_TITLE_KEYS[this.mode()]);

    readonly form = this.fb.group({
    code: [{ value: '', disabled: this.isKeyLocked(this.initialMode) }, Validators.required],
    name: [{ value: '', disabled: this.initialMode === 'view' }, Validators.required],
    categoryCode: [{ value: null as number | null, disabled: this.initialMode === 'view' }, Validators.required],
    goodsId: [{ value: null as number | null, disabled: true }, Validators.required],
    goodsCode: [{ value: '', disabled: false }, Validators.required],
    planningYear: [{ value: null as Date | null, disabled: this.initialMode === 'view' }, Validators.required],
    startingFrom: [{ value: null as Date | null, disabled: this.initialMode === 'view' }, Validators.required],
    startingTo: [
      { value: null as Date | null, disabled: this.initialMode === 'view' },
      [Validators.required, startingToAfterStartingFrom()],
    ],
    responsibleUnit: [{ value: null as number | null, disabled: this.initialMode === 'view' }, Validators.required],
    reserveTarget: [{ value: null as number | null, disabled: this.initialMode === 'view' }, Validators.required],
    content: [{ value: '', disabled: this.initialMode === 'view' }],
  });

    private isKeyLocked(mode: StrategicDialogMode): boolean {
      return mode === 'edit' || mode === 'view';
    }

  ngAfterViewInit(): void {
    if (this.mode() !== 'add') {
      return;
    }

    setTimeout(() => {
      const targetId = this.firstFocusableFieldIds.find((id) => {
        const element = document.getElementById(id) as HTMLInputElement | null;
        return !!element && !element.disabled;
      });

      const element = targetId ? document.getElementById(targetId) as HTMLInputElement | null : null;
      if (element) {
        element.focus();
        element.select?.();
      }
    });
  }

  ngOnInit(): void {
    this.applyInitialData();
    this.loadCategoryCodeOptions();
    this.loadGoodsOptions(this.form.get('categoryCode')?.value ?? null);
    this.loadresponsibleUnitOptions();

      // Mở khóa goodsId nếu đã có sẵn categoryCode (case edit/create/copy) và không phải mode view
    this.syncGoodsIdLockState(this.form.get('categoryCode')?.value ?? null);

      // Đổi Loại hàng hóa -> load lại Tên hàng hóa theo category mới, reset lựa chọn cũ
    this.form.get('categoryCode')?.valueChanges.subscribe((categoryCode) => {
        this.form.patchValue({ goodsId: null, goodsCode: '' }, { emitEvent: false });
        this.loadGoodsOptions(categoryCode);
        this.syncGoodsIdLockState(categoryCode);
        this.syncSelectedCategoryName(categoryCode);
      });

      // Đổi Tên hàng hóa -> tự điền Mã hàng hóa từ đúng option đã chọn
    this.form.get('goodsId')?.valueChanges.subscribe((goodsId) => {
        const selected = this.goodsOptions().find((g) => g.value === goodsId);
        this.form.patchValue({ goodsCode: selected?.code ?? '' }, { emitEvent: false });
  });

    this.form.get('startingFrom')?.valueChanges.subscribe(() => {
      this.form.get('startingTo')?.updateValueAndValidity({ emitEvent: false });
    });
  }

  /** Tên hàng hóa chỉ mở khi đã chọn Loại hàng hóa; mode Xem thì luôn khóa. */
    private syncGoodsIdLockState(categoryCode: number | null): void {
      const goodsIdControl = this.form.get('goodsId');
      if (!goodsIdControl) {
        return;
      }
      if (this.isView()) {
        goodsIdControl.disable({ emitEvent: false });
        return;
      }
      if (categoryCode == null) {
        goodsIdControl.disable({ emitEvent: false });
      } else {
        goodsIdControl.enable({ emitEvent: false });
      }
    }

  private applyInitialData(): void {
      const editData = this.editData;
      if (!editData) {
        return;
      }
      const isCopy = this.mode() === 'copy';
      this.form.patchValue({
        code: isCopy ? '' : editData.code,
        name: editData.name,
        categoryCode: editData.categoryCode,
        goodsId: editData.goodsId,
        goodsCode: editData.goodsCode,
        planningYear: this.toPlanningYearDate(editData.planningYear),
        startingFrom: this.toDateValue(editData.startingFrom),
        startingTo: this.toDateValue(editData.startingTo),
        responsibleUnit: editData.responsibleUnit,
        reserveTarget: editData.reserveTarget,
        content: editData.content,
      });
    }

    private toPlanningYearDate(year: number | null | undefined): Date | null {
      return year == null ? null : new Date(year, 0, 1);
    }

    private toDateValue(value: string | null | undefined): Date | null {
      if (!value) {
        return null;
      }

      const [year, month, day] = value.slice(0, 10).split('-').map(Number);
      return year && month && day ? new Date(year, month - 1, day) : null;
    }

    private toDateString(value: Date | null): string {
      if (!value) {
        return '';
      }

      const year = value.getFullYear();
      const month = String(value.getMonth() + 1).padStart(2, '0');
      const day = String(value.getDate()).padStart(2, '0');
      return `${year}-${month}-${day}`;
    }
    
   
      private loadCategoryCodeOptions(): void {
        this.loadingCategoryCode.set(true);
        this.service.getCategoryCodes().subscribe({
          next: (rows) => {
            this.categoryCodeOptions.set(rows.map((row) => ({ value: Number(row.id), label: row.categoryName ?? row.categoryCode })));
            this.syncSelectedCategoryName(this.form.get('categoryCode')?.value ?? null);
            this.loadingCategoryCode.set(false);
          },
          error: () => this.loadingCategoryCode.set(false),
        });
      }

      private syncSelectedCategoryName(categoryCode: number | null): void {
        const selected = this.categoryCodeOptions().find((option) => option.value === categoryCode);
        this.selectedCategoryName.set(selected?.label ?? '');
      }
      
      private loadGoodsOptions(categoryCode: number | null): void {
          if (categoryCode == null) {
            this.goodsOptions.set([]);
            return;
          }
          this.loadingGoods.set(true);
          this.service.getGoodsCodes(categoryCode).subscribe({
            next: (rows) => {
              const options = rows.map((row) => ({
                value: Number(row.id),
                label: row.name ?? row.code,
                code: row.code ?? '',
              }));
              this.goodsOptions.set(options);
              this.loadingGoods.set(false);

              // Đồng bộ lại goodsCode theo goodsId ĐANG CÓ SẴN trong form
              // (bắt buộc phải làm ở đây vì lúc applyInitialData() patch goodsId,
              // options chưa tồn tại nên chưa tra được goodsCode tương ứng)
              const currentGoodsId = this.form.get('goodsId')?.value;
              const selected = options.find((g) => g.value === currentGoodsId);
              this.form.patchValue({ goodsCode: selected?.code ?? '' }, { emitEvent: false });
            },
            error: () => this.loadingGoods.set(false),
          });
        }

        private loadresponsibleUnitOptions(): void {
        this.loadingResponsibleUnit.set(true);
        this.service.getResponsibleUnits().subscribe({
          next: (rows) => {
            this.responsibleUnitOptions.set(rows.map((row) => ({ value: Number(row.id), label: row.name})));
            this.loadingResponsibleUnit.set(false);
          },
          error: () => this.loadingResponsibleUnit.set(false),
        });
      }

      handleSubmit(): void {
          if (this.isView()) {
            return;
          }
          if (this.form.invalid) {
            this.form.markAllAsTouched();
            return;
          }
          const raw = this.form.getRawValue();
          const planningYear = raw.planningYear instanceof Date
            ? raw.planningYear.getFullYear()
            : 0;
          const payload: StrategicRequest = {
            code: raw.code ?? '',
            name: raw.name ?? '',
            categoryCode: raw.categoryCode ?? 0,
            goodsId: raw.goodsId ?? 0,
            planningYear,
            startingFrom: this.toDateString(raw.startingFrom),
            startingTo: this.toDateString(raw.startingTo),
            responsibleUnit: raw.responsibleUnit ?? 0,
            reserveTarget: raw.reserveTarget ?? 0,
            content: raw.content ?? '',
            status: STRATEGIC_STATUS.ACTIVE,
          };
          this.submitting.set(true);
          const request =
            this.isEdit() && this.editData
              ? this.service.update({ ...payload, strategicId: this.editData.strategicId })
              : this.service.create(payload);
          request.subscribe({
            next: (record) => {
              this.submitting.set(false);
              // Trả kèm chế độ LÚC LƯU: mở ở Xem rồi bấm Sửa thì mode đã đổi, facade phải báo đúng câu.
              this.dialogRef.close({ record, savedMode: this.mode() });
            },
            error: () => {
              this.submitting.set(false);
            },
          });
        }

      handleCancel(): void {
    if (this.isView() || !this.form.dirty) {
      this.dialogRef.close(null);
      return;
    }

    // Confirm exit dialog (dirty check)
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('strategic.message.exitConfirmTitle'),
        description: this.translate.instant('strategic.message.exitConfirmDesc'),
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
}