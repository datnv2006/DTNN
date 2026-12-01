import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal, TemplateRef, ViewChild } from '@angular/core';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmCheckboxComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmInputnumberComponent,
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
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { ApiConfigService } from '../../../api-config/services/api-config.service';
import {
  handleReportCodeInput,
  normalizeReportCode,
  normalizeReportParameterName,
  REPORT_STATUS,
} from '../../../shared/constants/report-shared.const';
import { NO_POSITION_CONFLICT, SelectOption } from '../../../shared/dto/report-shared.dto';
import {
  isApiElementType,
  isDateElementType,
  PARAM_CONFIG_TYPE,
  PARAM_CONFIG_TYPE_OPTION_KEYS,
  PARAM_DATA_TYPES,
  PARAM_ELEMENT_TYPE,
  PARAM_ELEMENT_TYPES,
  PARAM_USAGE,
  PARAM_USAGE_OPTION_KEYS,
  POSITION_COL,
  POSITION_ROW,
  REPORT_PARAMETER_MAX_LENGTH,
} from '../../constants/report-management.const';
import { ReportConfig } from '../../dto/report-config.dto';
import { ReportParameter, ReportParameterRequest } from '../../dto/report-parameter.dto';
import { ReportParameterService } from '../../services/report-parameter.service';
import { PARAMETER_LIST_COLUMNS } from './parameter-config-dialog.const';

/** Dữ liệu dialog nhận vào. */
interface ParameterConfigDialogData {
  report: ReportConfig;
}

const toFlag = (value: boolean | null | undefined): number => (value ? 1 : 0);
const fromFlag = (value: number | null | undefined): boolean => value === 1;

/**
 * Cấu hình **tham số** của một báo cáo.
 *
 * <p>Mỗi tham số là một ô trên lưới form động của màn *Xem/Xuất báo cáo*: `positionX` là dòng,
 * `positionY` là cột. Đặt trùng ô thì backend tự đổi chỗ tham số cũ — FE chỉ cảnh báo trước
 * qua `check-position`.</p>
 */
@Component({
  selector: 'cdtnn-parameter-config-dialog',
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
    CDTNNTableModule,
    RowActionsComponent,
    CmmInputnumberComponent,
    CmmCheckboxComponent,
    CmmTextareaDirective,
  ],
  templateUrl: './parameter-config-dialog.component.html',
  styleUrl: './parameter-config-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ParameterConfigDialogComponent implements OnInit {
  @ViewChild('positionColTemplate', { static: true }) positionColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  private readonly fb = inject(FormBuilder);
  private readonly service = inject(ReportParameterService);
  private readonly apiConfigService = inject(ApiConfigService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly feedback = inject(CrudFeedbackService);

  private readonly dialogData = this.dialogConfig.data as ParameterConfigDialogData;
  readonly report = this.dialogData.report;

  readonly maxLength = REPORT_PARAMETER_MAX_LENGTH;
  readonly activeStatus = REPORT_STATUS.ACTIVE;
  readonly fixedConfigType = PARAM_CONFIG_TYPE.FIXED;
  readonly positionRow = POSITION_ROW;
  readonly positionCol = POSITION_COL;

  // Mã kỹ thuật (Textbox, Selectbox, String, Long…) — hiện nguyên văn, không dịch.
  readonly dataTypeOptions: SelectOption<string>[] = PARAM_DATA_TYPES.map((value) => ({
    label: value,
    value,
  }));
  readonly elementTypeOptions: SelectOption<string>[] = PARAM_ELEMENT_TYPES.map((value) => ({
    label: value,
    value,
  }));
  readonly configTypeOptions: SelectOption[] = PARAM_CONFIG_TYPE_OPTION_KEYS.map((item) => ({
    label: this.translate.instant(item.labelKey),
    value: item.value,
  }));
  readonly usageOptions: SelectOption<string>[] = PARAM_USAGE_OPTION_KEYS.map((item) => ({
    label: this.translate.instant(item.labelKey),
    value: item.value,
  }));

  readonly parameters = signal<ReportParameter[]>([]);
  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly editingId = signal<number | null>(null);
  readonly apiOptions = signal<SelectOption[]>([]);
  /** Tham số cùng báo cáo — nguồn cho cấu hình "lấy giá trị tham số khác". */
  readonly siblingOptions = signal<SelectOption<string>[]>([]);

  readonly form = this.fb.group({
    name: ['', Validators.required],
    hiddenName: ['', Validators.required],
    type: ['String' as string, Validators.required],
    elementType: [PARAM_ELEMENT_TYPE.TEXTBOX as string, Validators.required],
    reportApiId: [null as number | null],
    defaultValue: [''],
    format: [''],
    positionX: [
      1 as number | null,
      [
        Validators.min(POSITION_ROW.MIN),
        Validators.max(POSITION_ROW.MAX),
        Validators.pattern(/^\d+$/),
      ],
    ],
    positionY: [
      1 as number | null,
      [
        Validators.min(POSITION_COL.MIN),
        Validators.max(POSITION_COL.MAX),
        Validators.pattern(/^\d+$/),
      ],
    ],
    bindingValue: [''],
    bindingLabel: [''],
    columnsShow: [''],
    headersShow: [''],
    sizeColumnsShow: [''],
    scriptOnChange: [''],
    description: [''],
    required: [false],
    disable: [false],
    hidden: [false],
    showLabel: [true],
    paramUsage: [PARAM_USAGE.BOTH as string],
    isOrgUnit: [false],
    /** Cấu hình nguồn giá trị cho tham số phụ thuộc (refresh-by). */
    paramConfigs: this.fb.array<ReturnType<ParameterConfigDialogComponent['buildConfigGroup']>>([]),
  });

  get paramConfigs(): FormArray {
    return this.form.controls.paramConfigs as unknown as FormArray;
  }

  columns: ColumnDefinition[][] = [];

  ngOnInit(): void {
    this.columns = PARAMETER_LIST_COLUMNS(this.positionColTemplate, this.actionColTemplate);
    this.loadParameters();
    this.loadApiOptions();
  }

  handleEdit(row: ReportParameter): void {
    this.editingId.set(row.reportParameterId);
    this.form.patchValue({
      name: row.name,
      hiddenName: row.hiddenName,
      type: row.type,
      elementType: row.elementType,
      reportApiId: row.reportApiId ?? null,
      defaultValue: row.defaultValue ?? '',
      format: row.format ?? '',
      positionX: row.positionX ?? 1,
      positionY: row.positionY ?? 1,
      bindingValue: row.bindingValue ?? '',
      bindingLabel: row.bindingLabel ?? '',
      columnsShow: row.columnsShow ?? '',
      headersShow: row.headersShow ?? '',
      sizeColumnsShow: row.sizeColumnsShow ?? '',
      scriptOnChange: row.scriptOnChange ?? '',
      description: row.description ?? '',
      required: fromFlag(row.required),
      disable: fromFlag(row.disable),
      hidden: fromFlag(row.hidden),
      showLabel: fromFlag(row.showLabel),
      paramUsage: row.paramUsage || PARAM_USAGE.BOTH,
      isOrgUnit: fromFlag(row.isOrgUnit),
    });
    this.paramConfigs.clear();
    (row.paramConfigs ?? []).forEach((config) => {
      this.paramConfigs.push(this.buildConfigGroup(config.code, config.type, config.value ?? ''));
    });
  }

  handleHiddenNameInput(event: Event): void {
    handleReportCodeInput(
      event,
      (value) => this.form.controls.hiddenName.setValue(value),
      normalizeReportParameterName,
    );
  }

  handleConfigCodeInput(event: Event, index: number): void {
    handleReportCodeInput(
      event,
      (value) => this.paramConfigs.at(index).get('code')?.setValue(value),
      normalizeReportCode,
    );
  }

  handleCancelEdit(): void {
    const reset = () => this.resetForm();
    if (this.form.dirty) {
      this.feedback.confirmDiscardChanges(reset);
      return;
    }
    reset();
  }

  private resetForm(): void {
    this.editingId.set(null);
    this.form.reset({
      name: '',
      hiddenName: '',
      type: 'String',
      elementType: PARAM_ELEMENT_TYPE.TEXTBOX,
      reportApiId: null,
      defaultValue: '',
      format: '',
      positionX: 1,
      positionY: 1,
      bindingValue: '',
      bindingLabel: '',
      columnsShow: '',
      headersShow: '',
      sizeColumnsShow: '',
      scriptOnChange: '',
      description: '',
      required: false,
      disable: false,
      hidden: false,
      showLabel: true,
      paramUsage: PARAM_USAGE.BOTH,
      isOrgUnit: false,
    });
    this.paramConfigs.clear();
  }

  handleAddConfigRow(): void {
    this.paramConfigs.push(this.buildConfigGroup('', PARAM_CONFIG_TYPE.FIXED, ''));
    this.form.markAsDirty();
  }

  handleRemoveConfigRow(index: number): void {
    this.paramConfigs.removeAt(index);
    this.form.markAsDirty();
  }

  handlePositionKeyDown(event: KeyboardEvent, min: number, max: number): void {
    if (event.ctrlKey || event.metaKey || event.altKey || event.key.length !== 1) {
      return;
    }
    if (!(/^\d$/.test(event.key) && event.target instanceof HTMLInputElement)) {
      event.preventDefault();
      return;
    }
    const input = event.target;
    const start = input.selectionStart ?? input.value.length;
    const end = input.selectionEnd ?? start;
    const candidate = `${input.value.slice(0, start)}${event.key}${input.value.slice(end)}`;
    if (candidate && (Number(candidate) < min || Number(candidate) > max)) {
      event.preventDefault();
    }
  }

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const payload = this.buildPayload();

    // Cảnh báo trước khi backend tự đổi chỗ tham số đang chiếm ô đó.
    this.service.checkPosition(payload).subscribe({
      next: (result) => {
        // -1 = ô còn trống. So tường minh, KHÔNG dùng truthy: backend trả object nên
        // `if (result)` luôn đúng.
        if (result?.conflictParamId !== NO_POSITION_CONFLICT) {
          this.confirmPositionSwap(payload);
          return;
        }
        this.save(payload);
      },
      // check-position chỉ để cảnh báo; hỏng thì vẫn cho lưu, backend là chốt chặn thật.
      error: () => this.save(payload),
    });
  }

  handleDelete(row: ReportParameter): void {
    if (Number(row.status) !== REPORT_STATUS.ACTIVE) {
      this.feedback.showWarning('common.recordInactive');
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('reportParameter.message.deleteTitle'),
        description: this.translate.instant('reportParameter.message.deleteConfirm', { name: row.name }),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.delete',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          this.service.delete(row.reportParameterId).subscribe({
            next: () => {
              dialogRef.close(true);
              this.toastService.success(this.translate.instant('common.recordInactive'));
              this.loadParameters();
            },
            // Lỗi HTTP đã có toast từ AppInterceptor (Rule §6) -> chỉ cần đóng hộp thoại.
            error: () => dialogRef.close(false),
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  handleClose(): void {
    const close = () => this.dialogRef.close(null);
    if (!this.form.dirty) {
      close();
      return;
    }
    this.feedback.confirmDiscardChanges(close);
  }

  /** Control có lấy option từ nguồn API không — quyết định hiện dropdown "Nguồn dữ liệu". */
  showApiSource(): boolean {
    return isApiElementType(this.form.controls.elementType.value);
  }

  /** Control ngày — hiện ô "Định dạng" với gợi ý dd/MM/yyyy. */
  showDateFormat(): boolean {
    return isDateElementType(this.form.controls.elementType.value);
  }

  private buildConfigGroup(code: string, type: number, value: string) {
    return this.fb.group({
      code: [code, Validators.required],
      type: [type, Validators.required],
      value: [value],
    });
  }

  private buildPayload(): ReportParameterRequest {
    const raw = this.form.getRawValue();
    const editingId = this.editingId();
    const currentStatus =
      this.parameters().find((parameter) => parameter.reportParameterId === editingId)?.status ??
      REPORT_STATUS.ACTIVE;
    return {
      reportParameterId: editingId ?? undefined,
      reportConfigId: this.report.reportConfigId,
      name: raw.name?.trim() ?? '',
      hiddenName: normalizeReportParameterName(raw.hiddenName ?? ''),
      type: raw.type ?? 'String',
      elementType: raw.elementType ?? PARAM_ELEMENT_TYPE.TEXTBOX,
      reportApiId: raw.reportApiId ?? null,
      defaultValue: raw.defaultValue?.trim() || null,
      format: raw.format?.trim() || null,
      positionX: raw.positionX ?? null,
      positionY: raw.positionY ?? null,
      bindingValue: raw.bindingValue?.trim() || null,
      bindingLabel: raw.bindingLabel?.trim() || null,
      columnsShow: raw.columnsShow?.trim() || null,
      headersShow: raw.headersShow?.trim() || null,
      sizeColumnsShow: raw.sizeColumnsShow?.trim() || null,
      scriptOnChange: raw.scriptOnChange?.trim() || null,
      description: raw.description?.trim() || null,
      required: toFlag(raw.required),
      disable: toFlag(raw.disable),
      hidden: toFlag(raw.hidden),
      showLabel: toFlag(raw.showLabel),
      paramUsage: raw.paramUsage || PARAM_USAGE.BOTH,
      isOrgUnit: toFlag(raw.isOrgUnit),
      status: currentStatus,
      paramConfigs: this.paramConfigs.controls.map((control) => ({
        code: normalizeReportCode(String(control.value.code ?? '')),
        type: Number(control.value.type ?? PARAM_CONFIG_TYPE.FIXED),
        value: control.value.value ?? null,
      })),
    };
  }

  private confirmPositionSwap(payload: ReportParameterRequest): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('reportParameter.message.positionConflictTitle'),
        description: this.translate.instant('reportParameter.message.positionConflictConfirm'),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          dialogRef.close(true);
          this.save(payload);
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  private save(payload: ReportParameterRequest): void {
    const editingId = this.editingId();
    this.submitting.set(true);
    const request = editingId ? this.service.update(payload) : this.service.create(payload);
    request.subscribe({
      next: () => {
        this.submitting.set(false);
        this.toastService.success(
          this.translate.instant(
            editingId ? 'reportParameter.message.updateSuccess' : 'reportParameter.message.createSuccess',
          ),
        );
        this.form.markAsPristine();
        this.handleCancelEdit();
        this.loadParameters();
      },
      error: () => this.submitting.set(false),
    });
  }

  private loadParameters(): void {
    this.loading.set(true);
    this.service.listByReport(this.report.reportConfigId).subscribe({
      next: (rows) => {
        this.parameters.set(rows ?? []);
        this.siblingOptions.set(
          (rows ?? []).map((row) => ({ label: `${row.hiddenName} - ${row.name}`, value: row.hiddenName })),
        );
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  private loadApiOptions(): void {
    this.apiConfigService.getOptions().subscribe({
      next: (rows) =>
        this.apiOptions.set(rows.map((row) => ({ label: `${row.code} - ${row.name}`, value: row.id }))),
    });
  }
}
