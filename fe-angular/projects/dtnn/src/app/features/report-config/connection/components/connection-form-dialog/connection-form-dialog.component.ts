import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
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
import {
  buildStatusOptions,
  handleReportCodeTyping,
  normalizeReportCode,
  REPORT_CODE_PATTERN,
  REPORT_STATUS,
} from '../../../shared/constants/report-shared.const';
import {
  CONNECTION_DRIVER_DOMAIN_TYPE,
  CONNECTION_MAX_LENGTH,
  ConnectionDriverOption,
  normalizeConnectionDriver,
  toConnectionDriverOptions,
} from '../../constants/connection.const';
import { ConnectionFormDialogData, ConnectionRequest } from '../../dto/connection.dto';
import { ConnectionService } from '../../services/connection.service';
import { ApDomainService } from '@features/category/ap-domain/services/ap-domain.service';

@Component({
  selector: 'cdtnn-connection-form-dialog',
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
  templateUrl: './connection-form-dialog.component.html',
  styleUrl: '../../../shared/styles/report-form-dialog.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ConnectionFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(ConnectionService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly toastService = inject(ToastService);
  private readonly feedback = inject(CrudFeedbackService);

  private readonly dialogData = this.dialogConfig.data as ConnectionFormDialogData | undefined;
  readonly mode = this.dialogData?.mode ?? 'add';
  readonly editData = this.dialogData?.editData;
  readonly isEdit = this.mode === 'edit';

  readonly maxLength = CONNECTION_MAX_LENGTH;
  readonly driverOptions = signal<ConnectionDriverOption[]>(toConnectionDriverOptions([], this.editData?.driver));
  readonly statusOptions = buildStatusOptions((key) => this.translate.instant(key));

  /** Khoá tạm nút trong lúc chờ API — KHÁC với loading overlay toàn trang (Rule §11.5). */
  readonly submitting = signal(false);
  readonly testing = signal(false);

  readonly title = this.isEdit ? 'reportConnection.form.editTitle' : 'reportConnection.form.addTitle';

  readonly form = this.fb.group({
    // Trường khoá ở chế độ SỬA -> disabled trong FormBuilder, đọc bằng getRawValue() (Rule §8).
    code: [{ value: '', disabled: this.isEdit }, [Validators.required, Validators.pattern(REPORT_CODE_PATTERN)]],
    name: ['', Validators.required],
    url: ['', Validators.required],
    driver: ['', Validators.required],
    username: ['', Validators.required],
    password: [''],
    properties: [''],
    description: [''],
    status: [REPORT_STATUS.ACTIVE as number, Validators.required],
  });

  ngOnInit(): void {
    this.loadDriverOptions();
    if (!this.editData) {
      return;
    }
    this.form.patchValue({
      code: this.editData.code,
      name: this.editData.name,
      url: this.editData.url,
      driver: normalizeConnectionDriver(this.editData.driver),
      username: this.editData.username ?? '',
      // Mật khẩu KHÔNG bao giờ được API trả về; để trống = giữ nguyên giá trị cũ.
      password: '',
      properties: this.editData.properties ?? '',
      description: this.editData.description ?? '',
      status: this.editData.status,
    });
  }

  private loadDriverOptions(): void {
    this.apDomainService.getByTypeActive(CONNECTION_DRIVER_DOMAIN_TYPE).subscribe({
      next: (rows) => this.driverOptions.set(toConnectionDriverOptions(rows ?? [], this.editData?.driver)),
      // HTTP errors are surfaced by AppInterceptor; keep the current edit value selectable.
      error: () => this.driverOptions.set(toConnectionDriverOptions([], this.editData?.driver)),
    });
  }

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const payload = this.buildPayload();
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

  handleCodeInput(event: Event): void {
    handleReportCodeTyping(event, (value) => this.form.controls.code.setValue(value));
  }

  /** Kiểm tra kết nối bằng THÔNG TIN ĐANG NHẬP, chưa cần lưu. */
  handleTestConnect(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.testing.set(true);
    this.service.testConnect(this.buildPayload()).subscribe({
      next: () => {
        this.testing.set(false);
        this.toastService.success(this.translate.instant('reportConnection.message.testConnectSuccess'));
      },
      // Lỗi HTTP đã có toast từ AppInterceptor (Rule §6) -> chỉ tắt cờ đang kiểm tra.
      error: () => this.testing.set(false),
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

  private buildPayload(): ConnectionRequest {
    const raw = this.form.getRawValue();
    const password = raw.password?.trim() ?? '';
    return {
      reportConnectionId: this.isEdit ? this.editData?.reportConnectionId : undefined,
      code: normalizeReportCode(raw.code ?? ''),
      name: raw.name?.trim() ?? '',
      url: raw.url?.trim() ?? '',
      driver: normalizeConnectionDriver(raw.driver),
      username: raw.username?.trim() ?? '',
      // Rỗng khi SỬA = giữ mật khẩu cũ, nên không gửi field.
      password: password || undefined,
      properties: raw.properties?.trim() || undefined,
      description: raw.description?.trim() || undefined,
      status: raw.status ?? REPORT_STATUS.ACTIVE,
    };
  }

}
