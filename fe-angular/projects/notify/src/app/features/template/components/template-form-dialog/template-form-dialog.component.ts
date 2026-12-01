import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { type AbstractControl, FormBuilder, ReactiveFormsModule, type ValidationErrors, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  CmmTextareaDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { debounceTime, distinctUntilChanged, map, startWith, switchMap } from 'rxjs';
import {
  CHANNEL_MOBILE,
  CHANNEL_NEEDS_SENDER,
  CHANNEL_SMS,
  CHANNEL_WEB,
  CONTENT_TYPE_OPTIONS,
  LINK_PLACEHOLDER_MOBILE,
  LINK_PLACEHOLDER_WEB,
  TEMPLATE_DEFAULT_RETRY,
  TEMPLATE_DEFAULT_RETRY_INTERVAL_SEC,
  TEMPLATE_MAX_LENGTH,
  TEMPLATE_STATUS,
} from '../../constants/template.const';
import type {
  NtfTemplate,
  TemplateDialogMode,
  TemplateFormDialogData,
  TemplatePreviewResponse,
} from '../../dto/template.dto';
import { TemplateService } from '../../services/template.service';

const DIALOG_TITLE_KEYS: Record<TemplateDialogMode, string> = {
  add: 'notifyTemplate.form.addTitle',
  edit: 'notifyTemplate.form.editTitle',
  view: 'notifyTemplate.form.viewTitle',
  copy: 'notifyTemplate.form.copyTitle',
};

// WEB: `/x` nhưng KHÔNG `//x` (đổi origin). MOBILE: scheme không phân biệt hoa thường.
const WEB_LINK = /^(\/(?!\/)|\$\{)/;
const MOBILE_LINK = /^([a-z][a-z0-9+.-]*:\/\/|\$\{)/i;

/**
 * Luật nhanh ở FE (luật chính ở backend `NotifyLinkPolicy`): rỗng đều hợp lệ.
 * WEB = `/...` hoặc `${...`; MOBILE = `<scheme>://...` hoặc `${...`; kênh khác không kiểm.
 */
export function linkTemplateValidator(control: AbstractControl): ValidationErrors | null {
  const value = String(control.value ?? '').trim();
  const channel = control.parent?.get('channelCode')?.value;
  if (!value) {
    return null;
  }
  if (channel === CHANNEL_WEB) {
    return WEB_LINK.test(value) ? null : { linkInvalid: 'web' };
  }
  if (channel === CHANNEL_MOBILE) {
    return MOBILE_LINK.test(value) ? null : { linkInvalid: 'mobile' };
  }
  return null;
}

/** Preview gọi khi người dùng gõ — 500ms để không bắn mỗi ký tự một request. */
const PREVIEW_DEBOUNCE_MS = 500;

/**
 * Dialog Thêm · Sửa · Nhân bản · Xem template thông báo.
 *
 * Bố cục 2 cột: **soạn** bên trái, **xem trước** bên phải (dialog rộng 1100px, facade đặt).
 * Toàn bộ điều khiển lấy từ `@cdtnn-core/ui` — đổi UI/UX sau này chỉ sửa ở lib.
 */
@Component({
  selector: 'ntf-template-form-dialog',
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
  templateUrl: './template-form-dialog.component.html',
  styleUrl: './template-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TemplateFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(TemplateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  private readonly data = this.dialogConfig.data as TemplateFormDialogData | undefined;
  private readonly initialMode: TemplateDialogMode = this.data?.mode ?? 'add';

  /** Signal chứ không phải hằng: chế độ Xem có nút "Sửa" mở khoá form NGAY trong dialog. */
  readonly mode = signal<TemplateDialogMode>(this.initialMode);
  readonly editData = this.data?.editData;
  readonly isView = computed(() => this.mode() === 'view');
  readonly isEdit = computed(() => this.mode() === 'edit');

  readonly maxLength = TEMPLATE_MAX_LENGTH;
  readonly contentTypeOptions = CONTENT_TYPE_OPTIONS;
  readonly orgUnits = this.data?.orgUnits ?? [];
  readonly modules = this.data?.modules ?? [];
  readonly channels = this.data?.channels ?? [];
  readonly smsEndpoints = this.data?.smsEndpoints ?? [];
  /** Dich san — `cmm-select` khong chay pipe cho `optionLabel` (xem `template-list`). */
  readonly statusOptions: { label: string; value: number }[] = [
    { label: this.translate.instant('common.active'), value: TEMPLATE_STATUS.ACTIVE },
    { label: this.translate.instant('common.inactive'), value: TEMPLATE_STATUS.INACTIVE },
  ];

  readonly submitting = signal(false);
  readonly preview = signal<TemplatePreviewResponse | null>(null);
  /** JSON biến mẫu gõ sai — báo tại chỗ, KHÔNG chặn Lưu (cột DB nhận chuỗi tự do). */
  readonly variablesError = signal(false);

  readonly title = computed(() => DIALOG_TITLE_KEYS[this.mode()]);

  /**
   * `titleTemplate` không bắt buộc và bị **cấm** với kênh SMS — backend ném
   * `notifyTemplate.validation.title.smsNotAllowed`. `bodyTemplate` bắt buộc (backend cũng chặn).
   */
  readonly form = this.fb.group({
    orgUnitCode: [null as string | null, Validators.required],
    moduleCode: [null as string | null, Validators.required],
    channelCode: [null as string | null, Validators.required],
    eventCode: ['', Validators.required],
    senderCode: [null as string | null],
    contentType: ['HTML' as string | null],
    retryNumber: [TEMPLATE_DEFAULT_RETRY as number | null, [Validators.min(0), Validators.max(10)]],
    retryIntervalSec: [TEMPLATE_DEFAULT_RETRY_INTERVAL_SEC as number | null,
      [Validators.min(10), Validators.max(86_400)]],
    status: [TEMPLATE_STATUS.ACTIVE as number | null, Validators.required],
    titleTemplate: [''],
    bodyTemplate: ['', Validators.required],
    linkTemplate: ['', linkTemplateValidator],
    sampleVariables: [''],
  });

  /** Chỉ kênh SMS mới chọn gateway; 3 kênh kia chỉ có MỘT đường gửi, cấu hình ở `backend.yml`. */
  readonly senderVisible = signal(false);
  readonly isSms = signal(false);
  /** Kênh đang chọn — đổi gợi ý + luật kiểm của ô Đường dẫn mở màn. */
  readonly channel = signal<string | null>(null);
  /** Backend bỏ qua link ở kênh EMAIL/SMS ⇒ chỉ hiện ô này với WEB/MOBILE. */
  readonly linkVisible = computed(() => this.channel() === CHANNEL_WEB || this.channel() === CHANNEL_MOBILE);
  readonly linkPlaceholder = computed(() =>
    this.channel() === CHANNEL_MOBILE ? LINK_PLACEHOLDER_MOBILE : LINK_PLACEHOLDER_WEB,
  );

  ngOnInit(): void {
    this.applyInitialData();
    this.applyModeToForm();
    this.watchChannel();
    this.watchPreview();
  }

  handleSwitchToEdit(): void {
    this.mode.set('edit');
    this.applyModeToForm();
  }

  /** Chế độ Xem bấm "Xoá": đóng dialog, facade mở hộp xác nhận (một nguồn câu chữ duy nhất). */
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
    // `copy` đi đường CREATE: facade đã xoá `id` trước khi truyền vào, nhưng vẫn kiểm `isEdit()`
    // ở đây để mở-ở-Xem-rồi-bấm-Sửa lưu đúng đường UPDATE.
    const request =
      this.isEdit() && this.editData?.id
        ? this.service.update(this.editData.id, payload)
        : this.service.create(payload);
    request.subscribe({
      next: (record: NtfTemplate): void => {
        this.submitting.set(false);
        this.dialogRef.close({ record, savedMode: this.mode() });
      },
      error: () => this.submitting.set(false),
    });
  }

  private buildPayload(): Partial<NtfTemplate> {
    const raw = this.form.getRawValue();
    return {
      orgUnitCode: raw.orgUnitCode ?? '',
      moduleCode: raw.moduleCode ?? '',
      channelCode: raw.channelCode ?? '',
      eventCode: (raw.eventCode ?? '').trim(),
      // SMS: gateway bắt buộc chọn; kênh khác gửi null để không lưu rác vào SENDER_CODE.
      senderCode: this.isSms() ? (raw.senderCode ?? null) : null,
      // SMS không có subject — backend ném lỗi nếu có, nên cắt ngay ở đây.
      titleTemplate: this.isSms() ? null : (raw.titleTemplate || null),
      bodyTemplate: raw.bodyTemplate ?? '',
      linkTemplate: this.linkVisible() ? raw.linkTemplate?.trim() || null : null,
      contentType: raw.contentType ?? null,
      retryNumber: raw.retryNumber ?? null,
      retryIntervalSec: raw.retryIntervalSec ?? null,
      sampleVariables: raw.sampleVariables || null,
      status: raw.status ?? TEMPLATE_STATUS.ACTIVE,
    };
  }

  private applyInitialData(): void {
    const d = this.editData;
    if (!d) {
      return;
    }
    this.form.patchValue({
      orgUnitCode: d.orgUnitCode,
      moduleCode: d.moduleCode,
      channelCode: d.channelCode,
      // Nhân bản: giữ nguyên 4 khoá để người dùng thấy bản gốc rồi tự đổi — `UK_NTF_TEMPLATE_1`
      // unique trên đúng bộ 4, không đổi thì backend trả `notifyTemplate.validation.duplicate`.
      eventCode: d.eventCode,
      senderCode: d.senderCode,
      contentType: d.contentType ?? 'HTML',
      retryNumber: d.retryNumber ?? TEMPLATE_DEFAULT_RETRY,
      retryIntervalSec: d.retryIntervalSec ?? TEMPLATE_DEFAULT_RETRY_INTERVAL_SEC,
      status: this.initialMode === 'copy' ? TEMPLATE_STATUS.ACTIVE : d.status,
      titleTemplate: d.titleTemplate ?? '',
      bodyTemplate: d.bodyTemplate ?? '',
      linkTemplate: d.linkTemplate ?? '',
      sampleVariables: d.sampleVariables ?? '',
    });
  }

  private applyModeToForm(): void {
    const readonly = this.mode() === 'view';
    for (const control of Object.values(this.form.controls)) {
      if (readonly) {
        control.disable({ emitEvent: false });
      } else {
        control.enable({ emitEvent: false });
      }
    }
  }

  /** Đổi kênh sang SMS thì xoá tiêu đề đang gõ — giữ lại là bấm Lưu ăn lỗi từ backend. */
  private watchChannel(): void {
    this.form.controls.channelCode.valueChanges
      .pipe(startWith(this.form.controls.channelCode.value), takeUntilDestroyed(this.destroyRef))
      .subscribe((code) => {
        const sms = code === CHANNEL_SMS;
        this.isSms.set(sms);
        this.channel.set(code);
        this.form.controls.linkTemplate.updateValueAndValidity({ emitEvent: false });
        this.senderVisible.set(!!code && CHANNEL_NEEDS_SENDER.includes(code));
        if (sms && this.form.controls.titleTemplate.value) {
          this.form.controls.titleTemplate.setValue('', { emitEvent: false });
        }
      });
  }

  /**
   * Xem trước: nghe 3 ô soạn, debounce rồi gọi backend render FreeMarker.
   *
   * `switchMap` để lượt gõ sau **huỷ** lượt trước — `mergeMap` thì thứ tự trả về không bảo đảm,
   * kết quả cũ có thể ghi đè kết quả mới và preview hiện lệch nội dung đang gõ.
   *
   * Khoá so sánh dựng bằng `JSON.stringify` của đúng 3 ô, KHÔNG nối chuỗi bằng dấu cách: nối
   * bằng dấu cách thì ('a b', '') và ('a', 'b') ra cùng một khoá, `distinctUntilChanged` coi là
   * không đổi và preview đứng im ở nội dung cũ. `valueChanges` bắn cho MỌI ô (kể cả `status`)
   * nên bộ lọc này là chỗ duy nhất chặn request vô ích.
   */
  private watchPreview(): void {
    this.form.valueChanges
      .pipe(
        startWith(this.form.getRawValue()),
        map((): string => {
          const raw = this.form.getRawValue();
          return JSON.stringify([raw.titleTemplate, raw.bodyTemplate, raw.linkTemplate, raw.channelCode, raw.sampleVariables]);
        }),
        distinctUntilChanged(),
        debounceTime(PREVIEW_DEBOUNCE_MS),
        switchMap(() => {
          const raw = this.form.getRawValue();
          return this.service.preview({
            titleTemplate: raw.titleTemplate ?? '',
            bodyTemplate: raw.bodyTemplate ?? '',
            linkTemplate: this.linkVisible() ? (raw.linkTemplate ?? '') : '',
            channelCode: raw.channelCode,
            variables: this.parseVariables(raw.sampleVariables),
          });
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({ next: (res: TemplatePreviewResponse): void => this.preview.set(res) });
  }

  /**
   * Biến mẫu do FE tự parse rồi gửi lên `variables`.
   *
   * Backend chỉ đọc `SAMPLE_VARIABLES` đã lưu khi CẢ `titleTemplate` và `bodyTemplate` đều null —
   * dialog luôn gửi nội dung đang soạn nên nhánh đó không bao giờ chạy.
   */
  private parseVariables(json?: string | null): Record<string, unknown> | null {
    if (!json?.trim()) {
      this.variablesError.set(false);
      return null;
    }
    try {
      const parsed: unknown = JSON.parse(json);
      const ok = !!parsed && typeof parsed === 'object' && !Array.isArray(parsed);
      this.variablesError.set(!ok);
      return ok ? (parsed as Record<string, unknown>) : null;
    } catch {
      this.variablesError.set(true);
      return null;
    }
  }
}
