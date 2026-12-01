import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  DestroyRef,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmRadiobuttonComponent,
  CmmSelectComponent,
  CmmSelectProps,
  CmmTextDirective,
  CmmTooltipDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { THREAD_MANAGEMENT_STATUS } from '../../constants/thread-management.const';
import type {
  ThreadGroupNode,
  ThreadManagementDialogMode,
  ThreadManagementFormValue,
  ThreadProcess,
  ThreadProcessDialogData,
} from '../../dto/thread-management.dto';
import { ThreadManagementService } from '../../services/thread-management.service';
import { JsonTreeEditorComponent } from '../json-tree-editor/json-tree-editor.component';

export interface TwoColumnOption {
  value: string;
  code: string;
  label: string;
}

type SelectOption = { label: string; value: string };

@Component({
  selector: 'cdtnn-thread-process-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmRadiobuttonComponent,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmTextDirective,
    CmmTooltipDirective,
    ValidationDirective,
    JsonTreeEditorComponent,
  ],
  templateUrl: './process-form-dialog.component.html',
  styleUrl: './process-form-dialog.component.scss',
  providers: [ThreadManagementService],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProcessFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(ThreadManagementService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly cdr = inject(ChangeDetectorRef);

  readonly data = this.dialogConfig.data as ThreadProcessDialogData | undefined;
  readonly mode: ThreadManagementDialogMode = this.data?.mode ?? 'create';
  readonly editData = this.data?.editData;
  readonly isView = this.mode === 'view';
  readonly submitting = signal(false);
  readonly invalidParams = signal(false);
  readonly lockRequired = signal(false);

  readonly scheduleTypeOptions: TwoColumnOption[] = [
    {
      value: 'DURATION',
      code: 'DURATION',
      label: this.translate.instant('threadManagement.scheduleType.duration'),
    },
    {
      value: 'CRON',
      code: 'CRON',
      label: this.translate.instant('threadManagement.scheduleType.cron'),
    },
    {
      value: 'DELAY',
      code: 'DELAY',
      label: this.translate.instant('threadManagement.scheduleType.delay'),
    },
  ];

  readonly statusOptions: TwoColumnOption[] = [
    {
      value: THREAD_MANAGEMENT_STATUS.active,
      code: '1',
      label: this.translate.instant('threadManagement.status.active'),
    },
    {
      value: THREAD_MANAGEMENT_STATUS.inactive,
      code: '0',
      label: this.translate.instant('threadManagement.status.inactive'),
    },
  ];

  readonly scheduleTypeProps: CmmSelectProps = {
    inputId: 'thread-process-schedule-type',
    options: this.scheduleTypeOptions,
    optionLabel: 'label',
    optionValue: 'value',
    fluid: true,
    placeholder: this.translate.instant('threadManagement.placeholder.scheduleType'),
    dropdownIcon: 'pi pi-search',
    panelStyleClass: 'thread-select-2col-panel',
  };

  readonly statusProps: CmmSelectProps = {
    inputId: 'thread-process-status',
    options: this.statusOptions,
    optionLabel: 'label',
    optionValue: 'value',
    fluid: true,
    placeholder: this.translate.instant('threadManagement.placeholder.status'),
    dropdownIcon: 'pi pi-search',
    panelStyleClass: 'thread-select-2col-panel thread-select-2col-panel--status',
  };

  readonly booleanOptions: SelectOption[] = [
    { value: '1', label: this.translate.instant('threadManagement.boolean.enable') },
    { value: '0', label: this.translate.instant('threadManagement.boolean.disable') },
  ];
  readonly appOptions: SelectOption[] = (this.data?.activeApps ?? [])
    .map((app) => ({
      value: String(app.id ?? ''),
      label: String(app.name ?? app.id ?? ''),
    }))
    .filter((option) => option.value.length > 0);

  readonly form = this.fb.group({
    id: [{ value: '', disabled: true }],
    name: ['', Validators.required],
    appId: [''],
    groupId: [''],
    scheduleType: ['', Validators.required],
    scheduleValue: ['', Validators.required],
    status: [THREAD_MANAGEMENT_STATUS.active as string, Validators.required],
    shedLock: ['0', Validators.required],
    lockAtLeast: [''],
    lockAtMost: [''],
    autoStart: ['0', Validators.required],
    className: ['', Validators.required],
    description: [''],
    params: ['{}', Validators.required],
  });

  ngOnInit(): void {
    this.patchInitialData();
    this.form.controls.shedLock.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.updateLockValidators());
    this.form.controls.autoStart.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.cdr.markForCheck());
    this.form.controls.appId.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      if (!this.isView) {
        this.form.controls.groupId.setValue('');
      }
      this.cdr.markForCheck();
    });
    this.form.controls.scheduleType.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      if (!this.isView && this.form.dirty) {
        this.form.controls.scheduleValue.setValue('');
      }
      this.cdr.markForCheck();
    });
    this.updateLockValidators();
  }

  get titleKey(): string {
    if (this.mode === 'view') {
      return 'threadManagement.form.viewTitle';
    }
    if (this.mode === 'edit') {
      return 'threadManagement.form.editTitle';
    }
    return 'threadManagement.form.createTitle';
  }

  get groupOptions(): SelectOption[] {
    const allGroups = this.flattenGroups(this.data?.groupTree ?? []);
    const selectedAppId = this.form.controls.appId.value;
    if (!selectedAppId) {
      return allGroups.map((group) => ({ label: group.name, value: group.id }));
    }
    const filtered = allGroups.filter((g) => g.appId === selectedAppId || g.parentId === selectedAppId);
    if (filtered.length > 0) {
      const matchedIds = new Set(filtered.map((g) => g.id));
      const result: ThreadGroupNode[] = [...filtered];
      // Kéo thêm mọi nhóm con cháu của các nhóm đã khớp; lặp tới khi một lượt không thêm được nhóm nào.
      let added: boolean;
      do {
        added = false;
        for (const g of allGroups) {
          if (!matchedIds.has(g.id) && g.parentId && matchedIds.has(g.parentId)) {
            matchedIds.add(g.id);
            result.push(g);
            added = true;
          }
        }
      } while (added);
      return result.map((group) => ({ label: group.name, value: group.id }));
    }
    return allGroups.map((group) => ({ label: group.name, value: group.id }));
  }

  onShedLockChange(value: string): void {
    if (this.isView) {
      return;
    }
    if (this.form.controls.shedLock.value !== value) {
      this.form.controls.shedLock.setValue(value);
    }
    this.updateLockValidators();
  }

  onAutoStartChange(value: string): void {
    if (this.isView) {
      return;
    }
    if (this.form.controls.autoStart.value !== value) {
      this.form.controls.autoStart.setValue(value);
    }
    this.cdr.markForCheck();
  }

  handleSubmit(): void {
    if (this.isView || this.submitting()) {
      return;
    }
    if (!this.validateParams() || this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const raw = this.form.getRawValue() as ThreadManagementFormValue;
    const isLocked = raw.shedLock === '1';
    const payload: ThreadProcess = {
      id: raw.id || null,
      name: raw.name,
      appId: raw.appId || null,
      groupId: raw.groupId || null,
      scheduleType: raw.scheduleType,
      scheduleValue: raw.scheduleValue,
      status: raw.status,
      shedLock: raw.shedLock,
      lockAtLeast: isLocked ? raw.lockAtLeast?.trim() || null : null,
      lockAtMost: isLocked ? raw.lockAtMost?.trim() || null : null,
      autoStart: raw.autoStart,
      className: raw.className,
      description: raw.description || null,
      params: raw.params,
    };

    this.submitting.set(true);
    const request = this.mode === 'edit' ? this.service.updateProcess(payload) : this.service.createProcess(payload);
    request.subscribe({
      next: () => {
        this.submitting.set(false);
        this.dialogRef.close({ savedMode: this.mode === 'edit' ? 'edit' : 'create' });
      },
      error: () => this.submitting.set(false),
    });
  }

  getScheduleTypeOption(val: unknown): TwoColumnOption | undefined {
    if (!val) {
      return undefined;
    }
    if (typeof val === 'object' && val !== null && 'code' in val) {
      return val as TwoColumnOption;
    }
    const key = this.toOptionKey(val);
    if (key === undefined) {
      return undefined;
    }
    return this.scheduleTypeOptions.find((opt) => opt.value === key || opt.code === key);
  }

  /** Đổi giá trị chuỗi/số thành khóa để tra option; kiểu khác không tra được nên trả undefined. */
  private toOptionKey(val: unknown): string | undefined {
    if (typeof val === 'string') {
      return val;
    }
    if (typeof val === 'number') {
      return String(val);
    }
    return undefined;
  }

  getScheduleTypeCode(option: unknown): string {
    return this.getScheduleTypeOption(option)?.code ?? (typeof option === 'string' ? option : '');
  }

  getScheduleTypeLabel(option: unknown): string {
    return this.getScheduleTypeOption(option)?.label ?? '';
  }

  getStatusOption(val: unknown): TwoColumnOption | undefined {
    if (val === null || val === undefined || val === '') {
      return undefined;
    }
    if (typeof val === 'object' && val !== null && 'code' in val) {
      return val as TwoColumnOption;
    }
    const key = this.toOptionKey(val);
    if (key === undefined) {
      return undefined;
    }
    return this.statusOptions.find((opt) => opt.value === key || opt.code === key);
  }

  getStatusCode(option: unknown): string {
    return this.getStatusOption(option)?.code ?? (typeof option === 'string' ? option : '');
  }

  getStatusLabel(option: unknown): string {
    return this.getStatusOption(option)?.label ?? '';
  }

  handleCancel(): void {
    if (this.form.dirty && !this.isView) {
      this.feedback.confirm({
        titleKey: 'threadManagement.message.confirmCloseTitle',
        descriptionKey: 'threadManagement.message.confirmCloseMessage',
        onConfirm: () => this.dialogRef.close(null),
      });
      return;
    }
    this.dialogRef.close(null);
  }

  handleReset(): void {
    if (this.isView) {
      return;
    }
    this.form.reset({
      id: '',
      name: '',
      appId: '',
      groupId: '',
      scheduleType: '',
      scheduleValue: '',
      status: THREAD_MANAGEMENT_STATUS.active,
      shedLock: '0',
      lockAtLeast: '',
      lockAtMost: '',
      autoStart: '0',
      className: '',
      description: '',
      params: '{}',
    });
    this.invalidParams.set(false);
    this.updateLockValidators();
  }

  private patchInitialData(): void {
    const row = this.editData;
    if (!row) {
      this.form.patchValue({
        shedLock: '0',
        autoStart: '0',
      });
      if (this.isView) {
        this.form.disable({ emitEvent: false });
      }
      return;
    }

    const normalizeFlag = (value: unknown): string => {
      if (value === 1 || value === '1' || value === true || value === 'true') {
        return '1';
      }
      return '0';
    };

    const params = typeof row.params === 'string' ? row.params : JSON.stringify(row.params ?? {}, null, 2);
    this.form.patchValue({
      id: row.id ?? '',
      name: row.name ?? '',
      appId: row.appId ?? '',
      groupId: row.groupId ?? '',
      scheduleType: row.scheduleType ?? 'CRON',
      scheduleValue: row.scheduleValue ?? '',
      status: String(row.status ?? THREAD_MANAGEMENT_STATUS.active),
      shedLock: normalizeFlag(row.shedLock),
      lockAtLeast: row.lockAtLeast ?? '',
      lockAtMost: row.lockAtMost ?? '',
      autoStart: normalizeFlag(row.autoStart),
      className: row.className ?? '',
      description: row.description ?? '',
      params,
    });

    this.form.controls.id.disable({ emitEvent: false });
    if (this.isView) {
      this.form.disable({ emitEvent: false });
    }
  }

  private updateLockValidators(): void {
    const isLocked = this.form.controls.shedLock.value === '1';
    this.lockRequired.set(isLocked);

    const lockAtLeastCtrl = this.form.controls.lockAtLeast;
    const lockAtMostCtrl = this.form.controls.lockAtMost;

    if (isLocked) {
      lockAtLeastCtrl.setValidators([Validators.required]);
      lockAtMostCtrl.setValidators([Validators.required]);
      if (!this.isView) {
        lockAtLeastCtrl.enable({ emitEvent: false });
        lockAtMostCtrl.enable({ emitEvent: false });
      }
    } else {
      lockAtLeastCtrl.clearValidators();
      lockAtMostCtrl.clearValidators();
      lockAtLeastCtrl.setValue('', { emitEvent: false });
      lockAtMostCtrl.setValue('', { emitEvent: false });
      lockAtLeastCtrl.disable({ emitEvent: false });
      lockAtMostCtrl.disable({ emitEvent: false });
    }
    lockAtLeastCtrl.updateValueAndValidity({ emitEvent: false });
    lockAtMostCtrl.updateValueAndValidity({ emitEvent: false });
    this.cdr.markForCheck();
  }

  private validateParams(): boolean {
    try {
      JSON.parse(this.form.controls.params.value ?? '{}');
      this.invalidParams.set(false);
      return true;
    } catch {
      this.invalidParams.set(true);
      return false;
    }
  }

  private flattenGroups(nodes: ThreadGroupNode[]): ThreadGroupNode[] {
    return nodes.flatMap((node) => [node, ...this.flattenGroups(node.children ?? [])]);
  }
}
