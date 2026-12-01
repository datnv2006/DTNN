import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextareaDirective,
  CmmTextDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import {
  AUDIT_CLIENT_APP_CODE_PATTERN,
  AUDIT_CLIENT_APP_INTERNAL_CODE,
  AUDIT_CLIENT_APP_MAX_LENGTH,
  AUDIT_CLIENT_APP_STATUS,
} from '../../constants/audit-client-app.const';
import type {
  AuditClientApp,
  AuditClientAppDialogMode,
  AuditClientAppFormDialogData,
  AuditClientAppWrite,
} from '../../dto/audit-client-app.dto';
import { AuditClientAppService } from '../../services/audit-client-app.service';

const DIALOG_TITLE_KEYS: Record<AuditClientAppDialogMode, string> = {
  add: 'auditClientApp.form.addTitle',
  edit: 'auditClientApp.form.editTitle',
  view: 'auditClientApp.form.viewTitle',
};

/**
 * Dialog Thêm · Sửa · Xem ứng dụng ghi log. Mã ứng dụng bất biến sau khi tạo (khoá khi Sửa).
 * Lỗi nghiệp vụ của backend (trùng mã, chặn FPT…) đã được `AppInterceptor` toast — không toast lại.
 */
@Component({
  selector: 'log-audit-client-app-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmInputText,
    CmmTextareaDirective,
    CmmSelectComponent,
    CmmButtonComponent,
    ValidationDirective,
  ],
  templateUrl: './audit-client-app-form-dialog.component.html',
  styleUrl: './audit-client-app-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuditClientAppFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(AuditClientAppService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  private readonly data = this.dialogConfig.data as AuditClientAppFormDialogData | undefined;

  /** Signal vì chế độ Xem có nút "Sửa" mở khoá form ngay trong dialog. */
  readonly mode = signal<AuditClientAppDialogMode>(this.data?.mode ?? 'add');
  readonly editData: AuditClientApp | undefined = this.data?.editData;
  readonly isView = computed(() => this.mode() === 'view');
  readonly isEdit = computed(() => this.mode() === 'edit');
  readonly title = computed(() => DIALOG_TITLE_KEYS[this.mode()]);
  /** App nội bộ: không cho ngừng dùng/xoá (backend chặn) nên khoá ô Trạng thái + ẩn nút Xóa. */
  readonly isInternal = this.editData?.appCode === AUDIT_CLIENT_APP_INTERNAL_CODE;

  readonly maxLength = AUDIT_CLIENT_APP_MAX_LENGTH;
  readonly submitting = signal(false);

  /** Dialog mở SAU khi gói ngôn ngữ đã nạp nên `instant()` ở đây an toàn (khác field của màn danh sách). */
  readonly statusOptions: { label: string; value: number }[] = [
    { label: this.translate.instant('auditClientApp.status.active'), value: AUDIT_CLIENT_APP_STATUS.ACTIVE },
    { label: this.translate.instant('auditClientApp.status.inactive'), value: AUDIT_CLIENT_APP_STATUS.INACTIVE },
  ];

  readonly form = this.fb.group({
    appCode: ['', [Validators.required, Validators.pattern(AUDIT_CLIENT_APP_CODE_PATTERN)]],
    appName: ['', [Validators.required, Validators.maxLength(AUDIT_CLIENT_APP_MAX_LENGTH.appName)]],
    description: ['', Validators.maxLength(AUDIT_CLIENT_APP_MAX_LENGTH.description)],
    status: [AUDIT_CLIENT_APP_STATUS.ACTIVE as number | null, Validators.required],
  });

  ngOnInit(): void {
    this.applyInitialData();
    this.applyModeToForm();
    this.watchAppCode();
  }

  handleSwitchToEdit(): void {
    this.mode.set('edit');
    this.applyModeToForm();
  }

  handleRequestDelete(): void {
    this.dialogRef.close({ deleteRequested: true });
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  handleSubmit(): void {
    if (this.isView()) {
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const payload = this.buildPayload();
    this.submitting.set(true);
    const request =
      this.isEdit() && this.editData?.id
        ? this.service.update(this.editData.id, payload)
        : this.service.create(payload);
    request.subscribe({
      next: (record: AuditClientApp): void => {
        this.submitting.set(false);
        this.dialogRef.close({ record, savedMode: this.mode() });
      },
      error: (): void => this.submitting.set(false),
    });
  }

  private buildPayload(): AuditClientAppWrite {
    // `getRawValue` vì appCode bị `disable()` khi Sửa — `value` sẽ làm rơi mất trường này.
    const raw = this.form.getRawValue();
    return {
      appCode: (raw.appCode ?? '').trim(),
      appName: (raw.appName ?? '').trim(),
      description: (raw.description ?? '').trim() || null,
      status: raw.status ?? AUDIT_CLIENT_APP_STATUS.ACTIVE,
    };
  }

  private applyInitialData(): void {
    const d = this.editData;
    if (!d) {
      return;
    }
    this.form.patchValue({
      appCode: d.appCode,
      appName: d.appName,
      description: d.description ?? '',
      status: d.status,
    });
  }

  /** Xem: khoá hết. Sửa: khoá riêng `appCode` (bất biến) và `status` của app nội bộ. */
  private applyModeToForm(): void {
    const readonly = this.isView();
    for (const control of Object.values(this.form.controls)) {
      if (readonly) {
        control.disable({ emitEvent: false });
      } else {
        control.enable({ emitEvent: false });
      }
    }
    if (this.isEdit()) {
      this.form.controls.appCode.disable({ emitEvent: false });
      if (this.isInternal) {
        this.form.controls.status.disable({ emitEvent: false });
      }
    }
  }

  /** Mã ứng dụng luôn viết hoa — gõ thường vẫn ra đúng mẫu `A-Z0-9_`. */
  private watchAppCode(): void {
    this.form.controls.appCode.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((v) => {
      const upper = (v ?? '').toUpperCase();
      if (upper !== v) {
        this.form.controls.appCode.setValue(upper, { emitEvent: false });
      }
    });
  }
}
