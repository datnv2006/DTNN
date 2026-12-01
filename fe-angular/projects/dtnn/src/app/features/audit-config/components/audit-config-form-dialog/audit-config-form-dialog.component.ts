import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  CmmToggleswitchComponent,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { AUDIT_CONFIG_FLAG } from '../../constants/audit-config.const';
import type { AuditConfigFormDialogData, AuditConfigRequest, AuditFlag } from '../../dto/audit-config.dto';
import { AuditConfigService } from '../../services/audit-config.service';

/**
 * Dialog Thêm/Sửa cấu hình audit.
 * @param fb Form builder.
 * @param service Service audit config.
 * @param dialogConfig Dialog config.
 * @param dialogRef Dialog ref.
 */
@Component({
  selector: 'dtnn-audit-config-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CmmToggleswitchComponent,
    ValidationDirective,
  ],
  templateUrl: './audit-config-form-dialog.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuditConfigFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(AuditConfigService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);

  private readonly dialogData = this.dialogConfig.data as AuditConfigFormDialogData | undefined;
  readonly mode = this.dialogData?.mode ?? 'ADD';
  readonly editData = this.dialogData?.editData;
  readonly isEdit = this.mode === 'EDIT';

  readonly title = this.isEdit ? 'auditConfig.form.editTitle' : 'auditConfig.form.addTitle';
  readonly submitting = signal(false);
  readonly tableOptions = signal<{ label: string; value: string }[]>([]);
  readonly loadingTables = signal(true);
  /** Độ dài cột AUDIT_CONFIG.ENTITY_NAME — VARCHAR2(255 BYTE) trên DB. */
  readonly entityNameMaxLength = 255;

  readonly form = this.fb.group({
    entityName: ['', [Validators.required, Validators.maxLength(this.entityNameMaxLength)]],
    tableName: [null as string | null],
    enabled: [false],
    logInsert: [false],
    logUpdate: [false],
    logDelete: [false],
  });

  readonly enabled = toSignal(this.form.controls.enabled.valueChanges, {
    initialValue: this.form.controls.enabled.value,
  });

  ngOnInit(): void {
    this.applyInitialData();
    this.loadTableOptions();
  }

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const payload = this.toPayload();

    this.submitting.set(true);
    if (this.isEdit && this.editData) {
      this.feedback.confirmUpdate({
        confirm$: () => this.service.update(this.editData!.id, payload),
        successKey: 'auditConfig.message.updateSuccess',
        onDone: () => {
          this.submitting.set(false);
          this.dialogRef.close({ ...this.editData, ...payload });
        },
        onCancel: () => this.submitting.set(false),
      });
    } else {
      this.service.create(payload).subscribe({
        next: (result) => {
          this.submitting.set(false);
          this.dialogRef.close(result);
        },
        error: () => this.submitting.set(false),
      });
    }
  }

  /** Ghép payload từ form — dùng `??` thay vì ép kiểu để tránh lỗi runtime khi field rỗng/undefined. */
  private toPayload(): AuditConfigRequest {
    const raw = this.form.getRawValue();
    return {
      entityName: raw.entityName?.trim() ?? '',
      tableName: raw.tableName || undefined,
      enabled: this.toFlag(raw.enabled),
      logInsert: this.toFlag(raw.logInsert),
      logUpdate: this.toFlag(raw.logUpdate),
      logDelete: this.toFlag(raw.logDelete),
    };
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  private applyInitialData(): void {
    if (!this.editData) {
      return;
    }
    /** Cập nhật giá trị ban đầu cho form. 
     * @param entityName Tên entity.
     * @param tableName Tên bảng.
     * @param enabled Cờ Hiệu lực/Hết hiệu lực.
     * @param logInsert Cờ Log Insert.
     * @param logUpdate Cờ Log Update.
     * @param logDelete Cờ Log Delete.
    */
    this.form.patchValue({
      entityName: this.editData.entityName,
      tableName: this.editData.tableName ?? null,
      enabled: this.editData.enabled != null && this.editData.enabled === AUDIT_CONFIG_FLAG.YES,
      logInsert: this.editData.logInsert != null && this.editData.logInsert === AUDIT_CONFIG_FLAG.YES,
      logUpdate: this.editData.logUpdate != null && this.editData.logUpdate === AUDIT_CONFIG_FLAG.YES,
      logDelete: this.editData.logDelete != null && this.editData.logDelete === AUDIT_CONFIG_FLAG.YES,
    });
  }

  private loadTableOptions(): void {
    this.loadingTables.set(true);
    this.service.getTables().subscribe({
      next: (tables) => {
        this.tableOptions.set(tables.map((t) => ({ label: t, value: t })));
        this.loadingTables.set(false);
      },
      error: () => this.loadingTables.set(false),
    });
  }

  private toFlag(value: boolean | null): AuditFlag {
    return value ? AUDIT_CONFIG_FLAG.YES : AUDIT_CONFIG_FLAG.NO;
  }
}
