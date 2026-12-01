import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { type AbstractControl, FormBuilder, ReactiveFormsModule, type ValidationErrors, Validators } from '@angular/forms';
import {
  CdtnnFileUploadComponent,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmMultiselectComponent,
  CmmSelectComponent,
  CmmTextDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { startWith } from 'rxjs';
import {
  APP_CODE_PATTERN,
  BASE_URL_PLACEHOLDER,
  CLIENT_APP_CHANNEL,
  CLIENT_APP_CHANNEL_LABEL_KEY,
  CLIENT_APP_MAX_LENGTH,
  CLIENT_APP_STATUS,
  MOBILE_BASE_URL_PATTERN,
  WEB_BASE_URL_PATTERN,
} from '../../constants/client-app.const';
import type {
  ClientAppDialogMode,
  ClientAppFormDialogData,
  NtfClientApp,
  NtfClientAppWrite,
} from '../../dto/client-app.dto';
import { ClientAppService } from '../../services/client-app.service';
import { readServiceAccountFile } from '../../util/service-account-credential.util';

const DIALOG_TITLE_KEYS: Record<ClientAppDialogMode, string> = {
  add: 'notifyClientApp.form.addTitle',
  edit: 'notifyClientApp.form.editTitle',
  view: 'notifyClientApp.form.viewTitle',
};

/**
 * Địa chỉ gốc: MOBILE bắt buộc và phải dạng `scheme://...`; WEB tuỳ chọn, có thì phải `http(s)://...`.
 * Luật chính ở backend — đây chỉ chặn nhanh để khỏi chờ lượt gọi 400.
 */
export function baseUrlValidator(control: AbstractControl): ValidationErrors | null {
  const value = String(control.value ?? '').trim();
  const channel = control.parent?.get('channelCode')?.value;
  if (channel === CLIENT_APP_CHANNEL.MOBILE) {
    if (!value) {
      return { required: true };
    }
    return MOBILE_BASE_URL_PATTERN.test(value) ? null : { baseUrlInvalid: 'mobile' };
  }
  if (channel === CLIENT_APP_CHANNEL.WEB && value && !WEB_BASE_URL_PATTERN.test(value)) {
    return { baseUrlInvalid: 'web' };
  }
  return null;
}

/**
 * Dialog Thêm · Sửa · Xem ứng dụng nhận thông báo.
 *
 * Khoá Firebase là WRITE-ONLY: file `.json` đọc ở FE, chỉ gửi lên khi người dùng chọn file mới;
 * nội dung file KHÔNG BAO GIỜ được hiển thị hay giữ lại sau khi đóng dialog.
 */
@Component({
  selector: 'ntf-client-app-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmMultiselectComponent,
    CmmButtonComponent,
    CdtnnFileUploadComponent,
    ValidationDirective,
  ],
  templateUrl: './client-app-form-dialog.component.html',
  styleUrl: './client-app-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ClientAppFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(ClientAppService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly dialogService = inject(CommonDialogService);

  /**
   * `close()` GỐC — giữ trước khi bọc ở {@link installUnsavedChangesGuard}. Lối đóng có chủ đích
   * (lưu xong, người dùng đã xác nhận thoát) gọi cái này để không bị hỏi lại.
   */
  private readonly closeImmediately = this.dialogRef.close.bind(this.dialogRef);

  private readonly data = this.dialogConfig.data as ClientAppFormDialogData | undefined;

  readonly mode = signal<ClientAppDialogMode>(this.data?.mode ?? 'add');
  readonly editData = this.data?.editData;
  readonly isView = computed(() => this.mode() === 'view');
  readonly isEdit = computed(() => this.mode() === 'edit');
  readonly title = computed(() => DIALOG_TITLE_KEYS[this.mode()]);

  readonly maxLength = CLIENT_APP_MAX_LENGTH;
  readonly modules = this.data?.modules ?? [];
  /**
   * `disabled` truyền qua props: `cmm-multiselect` (core) bỏ trống `setDisabledState`,
   * nên `control.disable()` không khoá được ô — chế độ Xem vẫn mở được danh sách (DTNN_2026_PM-690).
   */
  readonly moduleProps = computed(() => ({
    options: this.modules,
    optionLabel: 'name',
    optionValue: 'code',
    filter: true,
    showToggleAll: false,
    fluid: true,
    maxSelectedLabels: 99,
    display: 'comma' as const,
    disabled: this.isView(),
  }));

  /** Dịch sẵn — `cmm-select` không chạy pipe cho `optionLabel`. */
  readonly channelOptions: { label: string; value: string }[] = [
    { label: this.translate.instant(CLIENT_APP_CHANNEL_LABEL_KEY['WEB']), value: CLIENT_APP_CHANNEL.WEB },
    { label: this.translate.instant(CLIENT_APP_CHANNEL_LABEL_KEY['MOBILE']), value: CLIENT_APP_CHANNEL.MOBILE },
  ];
  readonly statusOptions: { label: string; value: number }[] = [
    { label: this.translate.instant('common.active'), value: CLIENT_APP_STATUS.ACTIVE },
    { label: this.translate.instant('common.inactive'), value: CLIENT_APP_STATUS.INACTIVE },
  ];

  readonly submitting = signal(false);

  readonly form = this.fb.group({
    appCode: ['', [Validators.required, Validators.pattern(APP_CODE_PATTERN)]],
    appName: ['', Validators.required],
    channelCode: [null as string | null, Validators.required],
    baseUrl: ['', baseUrlValidator],
    moduleCodes: [[] as string[], Validators.required],
    status: [CLIENT_APP_STATUS.ACTIVE as number | null, Validators.required],
  });

  /** Kênh đang chọn — quyết định gợi ý Địa chỉ gốc và việc có hiện ô khoá Firebase. */
  readonly channel = signal<string | null>(null);
  readonly isMobile = computed(() => this.channel() === CLIENT_APP_CHANNEL.MOBILE);
  readonly baseUrlPlaceholder = computed(() =>
    this.isMobile() ? BASE_URL_PLACEHOLDER.MOBILE : BASE_URL_PLACEHOLDER.WEB,
  );

  // ----- Khoá Firebase (write-only) -----
  /** project_id đọc từ file vừa chọn — CHỈ project_id, không giữ nội dung ngoài `credentialText`. */
  readonly pickedProjectId = signal<string | null>(null);
  readonly credentialError = signal<string | null>(null);
  /** Người dùng bấm "Thay khoá" — hiện ô chọn file dù app đã có khoá. */
  readonly replacing = signal(false);
  /** Người dùng bấm "Xoá khoá" — gửi `clearCredential` khi Lưu. */
  readonly clearing = signal(false);
  private credentialText: string | null = null;

  readonly hasCredential = !!this.editData?.hasCredential;
  readonly existingProjectId = this.editData?.fcmProjectId ?? '';
  /** Ô chọn file hiện khi: chưa có khoá, hoặc đang Thay khoá. Không hiện ở chế độ Xem / khi đang Xoá khoá. */
  readonly showFilePicker = computed(
    () => !(this.isView() || this.clearing()) && (!this.hasCredential || this.replacing()),
  );

  /** Backend xoá khoá đang lưu khi đổi kênh MOBILE→WEB lúc cập nhật — báo trước cho người dùng. */
  readonly willClearBySwitch = computed(
    () => this.isEdit() && this.hasCredential && this.channel() === CLIENT_APP_CHANNEL.WEB,
  );

  ngOnInit(): void {
    this.applyInitialData();
    this.applyModeToForm();
    this.watchChannel();
    this.watchAppCode();
    this.installUnsavedChangesGuard();
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  /** Nhận file từ `cdtnn-file-upload` (core đã lọc đuôi `.json` + dung lượng); chỉ đọc file đầu. */
  async handleCredentialFiles(files: File[]): Promise<void> {
    const file = files[0];
    this.discardPickedCredential();
    if (!file) {
      return;
    }
    const res = await readServiceAccountFile(file);
    if ('errorKey' in res) {
      this.credentialError.set(res.errorKey);
      return;
    }
    this.credentialText = res.text;
    this.pickedProjectId.set(res.projectId);
  }

  handleReplaceCredential(): void {
    this.replacing.set(true);
    this.clearing.set(false);
  }

  handleClearCredential(): void {
    this.clearing.set(true);
    this.replacing.set(false);
    this.discardPickedCredential();
  }

  handleUndoCredentialChange(): void {
    this.clearing.set(false);
    this.replacing.set(false);
    this.discardPickedCredential();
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
      next: (record: NtfClientApp): void => {
        this.submitting.set(false);
        this.discardPickedCredential();
        this.closeImmediately({ record });
      },
      // Lỗi 400 tiếng Việt đã có toast từ AppInterceptor (Rule §6) — không toast lại.
      error: () => this.submitting.set(false),
    });
  }

  /**
   * Hỏi "Xác nhận thoát" khi Thêm/Sửa còn dữ liệu chưa lưu (DTNN_2026_PM-762).
   *
   * Bọc thẳng `dialogRef.close()` chứ không chỉ chặn ở `handleCancel()`: ESC và bấm ra nền tối
   * PrimeNG gọi `dialogRef.close()` trực tiếp, không qua component — khuôn `ap-domain-form-dialog`.
   */
  private installUnsavedChangesGuard(): void {
    this.dialogRef.close = (result?: unknown) => {
      if (this.hasUnsavedChanges()) {
        this.confirmExit(result);
        return;
      }
      this.closeImmediately(result);
    };
  }

  /** Khoá Firebase vừa chọn / bấm Xoá khoá không nằm trong `form` nên phải tính riêng. */
  private hasUnsavedChanges(): boolean {
    return !this.isView() && (this.form.dirty || !!this.credentialText || this.clearing());
  }

  /** Đóng hộp xác nhận TRƯỚC rồi mới đóng form — ngược lại hộp con còn treo trên stack dialog. */
  private confirmExit(result?: unknown): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('notifyClientApp.message.exitConfirmTitle'),
        description: this.translate.instant('notifyClientApp.message.exitConfirmDesc'),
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
  }

  private buildPayload(): NtfClientAppWrite {
    const raw = this.form.getRawValue();
    const mobile = raw.channelCode === CLIENT_APP_CHANNEL.MOBILE;
    const payload: NtfClientAppWrite = {
      appCode: (raw.appCode ?? '').trim(),
      appName: (raw.appName ?? '').trim(),
      channelCode: raw.channelCode ?? '',
      baseUrl: (raw.baseUrl ?? '').trim() || null,
      moduleCodes: raw.moduleCodes ?? [],
      status: raw.status ?? CLIENT_APP_STATUS.ACTIVE,
    };
    // Credential chỉ thuộc kênh MOBILE. Bỏ trống `credentialJson` khi sửa = backend giữ khoá cũ.
    if (mobile && this.credentialText) {
      payload.credentialJson = this.credentialText;
    }
    if (mobile && this.clearing()) {
      payload.clearCredential = true;
    }
    return payload;
  }

  private discardPickedCredential(): void {
    this.credentialText = null;
    this.pickedProjectId.set(null);
    this.credentialError.set(null);
  }

  private applyInitialData(): void {
    const d = this.editData;
    if (!d) {
      return;
    }
    this.form.patchValue({
      appCode: d.appCode,
      appName: d.appName,
      channelCode: d.channelCode,
      baseUrl: d.baseUrl ?? '',
      moduleCodes: d.moduleCodes ?? [],
      status: d.status,
    });
  }

  /** Xem: khoá hết. Sửa: khoá riêng `appCode` (bất biến sau khi tạo). */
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
    }
  }

  private watchChannel(): void {
    this.form.controls.channelCode.valueChanges
      .pipe(startWith(this.form.controls.channelCode.value), takeUntilDestroyed(this.destroyRef))
      .subscribe((code) => {
        this.channel.set(code);
        this.form.controls.baseUrl.updateValueAndValidity({ emitEvent: false });
      });
  }

  /** Mã ứng dụng luôn viết hoa — người dùng gõ thường vẫn ra đúng mẫu `A-Z0-9_`. */
  private watchAppCode(): void {
    this.form.controls.appCode.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((v) => {
      const upper = (v ?? '').toUpperCase();
      if (upper !== v) {
        this.form.controls.appCode.setValue(upper, { emitEvent: false });
      }
    });
  }
}
