import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  ToastService,
  ValidationDirective,
  CmmTextareaDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { ConnectionService } from '../../../connection/services/connection.service';
import {
  buildStatusOptions,
  handleReportCodeTyping,
  normalizeReportCode,
  REPORT_CODE_PATTERN,
  REPORT_STATUS,
} from '../../../shared/constants/report-shared.const';
import { SelectOption } from '../../../shared/dto/report-shared.dto';
import { API_CONFIG_MAX_LENGTH, API_SOURCE_TYPE, API_SOURCE_TYPE_OPTION_KEYS } from '../../constants/api-config.const';
import { ApiConfigFormDialogData, ApiConfigRequest } from '../../dto/api-config.dto';
import { ApiConfigService } from '../../services/api-config.service';
import { extractSqlBindParams } from '../../utils/api-config-params';

/** Trích mã tham số từ nội dung để xem trước — backend mới là nơi CHỐT (`ReportApiServiceImpl`). */
const previewParamCodes = (contents: string, type: number): string[] => {
  if (!contents || type === API_SOURCE_TYPE.JSON) {
    return [];
  }
  if (type === API_SOURCE_TYPE.SQL || type === API_SOURCE_TYPE.PROCEDURE) {
    return extractSqlBindParams(contents);
  }

  const pattern = /\{\s*(\w+)\s*\}/g;
  const found = new Set<string>();
  for (const match of contents.matchAll(pattern)) {
    found.add(match[1]);
  }
  return [...found];
};

@Component({
  selector: 'cdtnn-api-config-form-dialog',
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
    CmmTextareaDirective,
  ],
  templateUrl: './api-config-form-dialog.component.html',
  styleUrl: '../../../shared/styles/report-form-dialog.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ApiConfigFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(ApiConfigService);
  private readonly connectionService = inject(ConnectionService);
  private readonly translate = inject(TranslateService);
  private readonly languageChange = toSignal(this.translate.onLangChange, { initialValue: null });
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly toastService = inject(ToastService);
  private readonly feedback = inject(CrudFeedbackService);

  private readonly dialogData = this.dialogConfig.data as ApiConfigFormDialogData | undefined;
  readonly mode = this.dialogData?.mode ?? 'add';
  readonly editData = this.dialogData?.editData;
  readonly isEdit = this.mode === 'edit';

  readonly maxLength = API_CONFIG_MAX_LENGTH;
  readonly jsonType = API_SOURCE_TYPE.JSON;
  readonly procedureType = API_SOURCE_TYPE.PROCEDURE;
  readonly statusOptions = buildStatusOptions((key) => this.translate.instant(key));
  readonly typeOptions = computed<SelectOption[]>(() => {
    this.languageChange();
    return API_SOURCE_TYPE_OPTION_KEYS.map((item) => ({
      label: this.translate.instant(item.labelKey),
      value: item.value,
    }));
  });

  readonly submitting = signal(false);
  readonly connectionOptions = signal<SelectOption[]>([]);
  readonly loadingConnections = signal(true);

  /** Xem trước mã tham số suy ra từ nội dung — cập nhật theo từng lần gõ. */
  private readonly contentsValue = signal('');
  private readonly typeValue = signal<number>(API_SOURCE_TYPE.SQL);
  readonly paramPreview = computed(() => previewParamCodes(this.contentsValue(), this.typeValue()));

  readonly title = this.isEdit ? 'reportApi.form.editTitle' : 'reportApi.form.addTitle';

  readonly form = this.fb.group({
    code: [{ value: '', disabled: this.isEdit }, [Validators.required, Validators.pattern(REPORT_CODE_PATTERN)]],
    name: ['', Validators.required],
    type: [API_SOURCE_TYPE.SQL as number, Validators.required],
    reportConnectionId: [null as number | null],
    contents: [''],
    description: [''],
    status: [REPORT_STATUS.ACTIVE as number, Validators.required],
  });

  ngOnInit(): void {
    this.applyInitialData();
    this.loadConnectionOptions();
    this.form.controls.contents.valueChanges.subscribe((value) => this.contentsValue.set(value ?? ''));
    this.updateConnectionValidators(this.form.controls.type.value);
    this.form.controls.type.valueChanges.subscribe((value) => {
      const type = value ?? API_SOURCE_TYPE.SQL;
      this.typeValue.set(type);
      this.updateConnectionValidators(type);
    });
  }

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const raw = this.form.getRawValue();
    const type = raw.type ?? API_SOURCE_TYPE.SQL;
    const payload: ApiConfigRequest = {
      reportApiId: this.isEdit ? this.editData?.reportApiId : undefined,
      code: normalizeReportCode(raw.code ?? ''),
      name: raw.name?.trim() ?? '',
      type,
      // Chỉ nguồn SQL mới gắn kết nối CSDL; REST/JSON gửi null cho sạch dữ liệu.
      reportConnectionId: this.requiresConnection(type) ? (raw.reportConnectionId ?? null) : null,
      contents: raw.contents?.trim() || undefined,
      description: raw.description?.trim() || undefined,
      status: raw.status ?? REPORT_STATUS.ACTIVE,
    };

    this.submitting.set(true);
    const request = this.isEdit ? this.service.update(payload) : this.service.create(payload);
    request.subscribe({
      next: (result) => {
        this.submitting.set(false);
        this.dialogRef.close(result);
      },
      error: () => this.submitting.set(false),
    });
  }

  handleCancel(): void {
    const close = () => this.dialogRef.close(null);
    if (!this.form.dirty) {
      close();
      return;
    }
    this.feedback.confirmDiscardChanges(close);
  }

  handleCodeInput(event: Event): void {
    handleReportCodeTyping(event, (value) => this.form.controls.code.setValue(value));
  }

  private applyInitialData(): void {
    if (!this.editData) {
      return;
    }
    this.form.patchValue({
      code: this.editData.code,
      name: this.editData.name,
      type: this.editData.type,
      reportConnectionId: this.editData.reportConnectionId ?? null,
      contents: this.editData.contents ?? '',
      description: this.editData.description ?? '',
      status: this.editData.status,
    });
    this.contentsValue.set(this.editData.contents ?? '');
    this.typeValue.set(this.editData.type);
  }

  requiresConnection(type: number | null): boolean {
    return type === API_SOURCE_TYPE.SQL || type === API_SOURCE_TYPE.PROCEDURE;
  }

  private updateConnectionValidators(type: number | null): void {
    const control = this.form.controls.reportConnectionId;
    if (this.requiresConnection(type)) {
      control.setValidators(Validators.required);
    } else {
      control.clearValidators();
    }
    control.updateValueAndValidity({ emitEvent: false });
  }

  private loadConnectionOptions(): void {
    this.loadingConnections.set(true);
    this.connectionService.getOptions().subscribe({
      next: (rows) => {
        this.connectionOptions.set(rows.map((row) => ({ label: `${row.code} - ${row.name}`, value: row.id })));
        this.loadingConnections.set(false);
      },
      error: () => this.loadingConnections.set(false),
    });
  }
}
