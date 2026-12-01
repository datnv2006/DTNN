import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, type OnInit, signal } from '@angular/core';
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
  authFieldsFor,
  ENDPOINT_AUTH_NONE,
  ENDPOINT_AUTH_TYPE_OPTIONS,
  ENDPOINT_CONFIG_ACTIVE,
  ENDPOINT_CONFIG_DEFAULTS,
  ENDPOINT_CONFIG_LIMITS,
  ENDPOINT_HTTP_METHOD_OPTIONS,
  ENDPOINT_STATUS_OPTIONS,
  ENDPOINT_TYPE_OPTIONS,
  ENDPOINT_USAGE_LABEL,
  isInternalLookup,
  isLookup,
} from '../../constants/endpoint-config.const';
import type { EndpointConfigFormDialogData, EndpointConfigRequest, EndpointUsage } from '../../dto/endpoint-config.dto';
import { translatedOptions } from '../../endpoint-config.options';
import { EndpointConfigService } from '../../services/endpoint-config.service';
import { maxBytes, notBlank } from '../../validators/endpoint-config.validators';

/**
 * Khai một điểm kết nối.
 *
 * <p>Hai luật riêng của điểm NỘI BỘ (backend cũng chặn, đây chỉ là chặn sớm cho đỡ mất công):
 * không được khai xác thực riêng — phải đi theo phiên đăng nhập, nếu không là mất phân quyền dữ
 * liệu mà màn hình vẫn chạy bình thường; và bắt buộc có cặp trường giá trị/nhãn, thiếu thì dropdown
 * không dựng được.
 */
@Component({
  selector: 'cdtnn-endpoint-config-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmTextareaDirective,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
  ],
  templateUrl: './endpoint-config-form-dialog.component.html',
  styleUrl: './endpoint-config-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EndpointConfigFormDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(EndpointConfigService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);

  private readonly dialogData = this.dialogConfig.data as EndpointConfigFormDialogData | undefined;

  readonly mode = this.dialogData?.mode ?? 'add';
  readonly editData = this.dialogData?.editData;
  readonly isEdit = this.mode === 'edit';
  /** Chỉ đọc: cùng popup, khóa hết ô và bỏ nút Lưu. */
  readonly isView = this.mode === 'view';
  /** Xem và Sửa đều có sẵn bản ghi — phần "Dùng ở" tra được ở cả hai. */
  readonly hasRecord = this.isEdit || this.isView;

  readonly submitting = signal(false);
  /** Những chỗ đang trỏ vào điểm này — chỉ tra khi sửa, thêm mới thì chưa có mã để tra. */
  readonly usages = signal<EndpointUsage[]>([]);
  /** Khóa ô xác thực — chỉ điểm NỘI BỘ mới cấm khai xác thực riêng. */
  readonly isInternal = signal(isInternalLookup(ENDPOINT_CONFIG_DEFAULTS.endpointType));
  /** Bật/tắt khối "Dựng danh sách chọn" — cả hai loại LOOKUP đều cần cặp trường + cache. */
  readonly isLookupType = signal(isLookup(ENDPOINT_CONFIG_DEFAULTS.endpointType));
  /** Ô xác thực nào hiện theo Kiểu xác thực đang chọn (diem-ket-noi.md §4.3, PM-638). Nội bộ: không ô nào. */
  readonly authFields = signal(authFieldsFor(null));

  readonly title = this.resolveTitle();

  /** Giới hạn từng ô — để template hiện đúng con số trong thông báo. */
  readonly limits = ENDPOINT_CONFIG_LIMITS;

  // Nhãn dịch kịp theo file ngôn ngữ (xem translatedOptions) — `instant()` một lần từng kẹt ở mã.
  readonly typeOptions = translatedOptions(this.translate, ENDPOINT_TYPE_OPTIONS);
  readonly methodOptions = ENDPOINT_HTTP_METHOD_OPTIONS;
  private readonly allAuthTypeOptions = translatedOptions(this.translate, ENDPOINT_AUTH_TYPE_OPTIONS);
  /** Nội bộ: chỉ có "Theo phiên đăng nhập" (ô khóa). Bên thứ 3: không có lựa chọn "theo phiên". */
  readonly authTypeOptions = computed(() =>
    this.isInternal() ? this.allAuthTypeOptions() : this.allAuthTypeOptions().filter((option) => option.value !== ''),
  );
  readonly activeOptions = translatedOptions(this.translate, ENDPOINT_STATUS_OPTIONS);

  readonly form = this.fb.group({
    // Mã KHÓA khi sửa: chỗ khác trỏ vào điểm này bằng mã, backend cũng từ chối đổi.
    // notBlank: "   " không được lọt qua `required` rồi lên backend thành toast.
    // maxBytes: cột VARCHAR2(n) tính theo BYTE — chữ có dấu chiếm 2–3 byte.
    code: [
      { value: '', disabled: this.isEdit || this.isView },
      [Validators.required, notBlank, maxBytes(ENDPOINT_CONFIG_LIMITS.code)],
    ],
    name: ['', [maxBytes(ENDPOINT_CONFIG_LIMITS.name)]],
    endpointType: [ENDPOINT_CONFIG_DEFAULTS.endpointType as string, Validators.required],

    baseUrl: ['', [Validators.required, notBlank, maxBytes(ENDPOINT_CONFIG_LIMITS.baseUrl)]],
    path: ['', [maxBytes(ENDPOINT_CONFIG_LIMITS.path)]],
    httpMethod: [ENDPOINT_CONFIG_DEFAULTS.httpMethod as string, Validators.required],
    contentType: ['', [maxBytes(ENDPOINT_CONFIG_LIMITS.contentType)]],

    // Phần tích hợp bên thứ 3 (CLOB, không giới hạn độ dài). Trước 15/10/2026 màn KHÔNG có các ô này, phải khai
    // qua API — và sửa bằng màn là xoá trắng chúng (backend gán thẳng giá trị nhận được).
    headerTemplate: [''],
    requestTemplate: [''],
    responseExtract: [''],
    resultCheck: [''],

    authType: [''],
    authUsername: ['', [maxBytes(ENDPOINT_CONFIG_LIMITS.authUsername)]],
    apiKeyHeader: ['', [maxBytes(ENDPOINT_CONFIG_LIMITS.apiKeyHeader)]],
    credentialEnc: ['', [maxBytes(ENDPOINT_CONFIG_LIMITS.credential)]],
    // NUMBER(5) / NUMBER(6): ngoài khoảng là Oracle ném ORA-01438 kèm cả câu INSERT.
    retry: [
      ENDPOINT_CONFIG_DEFAULTS.retry as number | null,
      [Validators.min(0), Validators.max(ENDPOINT_CONFIG_LIMITS.retryMax)],
    ],

    cacheTtlSec: [
      ENDPOINT_CONFIG_DEFAULTS.cacheTtlSec as number | null,
      [Validators.min(0), Validators.max(ENDPOINT_CONFIG_LIMITS.cacheMax)],
    ],
    valueField: [ENDPOINT_CONFIG_DEFAULTS.valueField as string, [maxBytes(ENDPOINT_CONFIG_LIMITS.valueField)]],
    labelField: [ENDPOINT_CONFIG_DEFAULTS.labelField as string, [maxBytes(ENDPOINT_CONFIG_LIMITS.labelField)]],

    active: [ENDPOINT_CONFIG_ACTIVE as number],
  });

  ngOnInit(): void {
    this.applyInitialData();
    this.loadUsages();
    this.applyTypeRules(this.form.getRawValue().endpointType);
    this.form.controls.endpointType.valueChanges.subscribe((value) => this.applyTypeRules(value));
    this.form.controls.authType.valueChanges.subscribe(() => this.applyAuthRules());
    if (this.isView) {
      this.form.disable({ emitEvent: false });
    }
  }

  /** Khóa dịch tiêu đề popup: Xem trước, rồi Sửa, còn lại là Thêm mới. */
  private resolveTitle(): string {
    if (this.isView) {
      return 'endpointConfig.form.viewTitle';
    }
    if (this.isEdit) {
      return 'endpointConfig.form.editTitle';
    }
    return 'endpointConfig.form.addTitle';
  }

  /** Lỗi tra "Dùng ở" KHÔNG được chặn việc sửa: đây là thông tin phụ, để trống là đủ. */
  private loadUsages(): void {
    if (!(this.hasRecord && this.editData)) {
      return;
    }
    this.service.usedBy(this.editData.id).subscribe({
      next: (rows) => this.usages.set(rows ?? []),
      error: () => this.usages.set([]),
    });
  }

  usageLabel(usageType: string): string {
    return ENDPOINT_USAGE_LABEL[usageType] ?? usageType;
  }

  private applyInitialData(): void {
    const editData = this.editData;
    if (!editData) {
      return;
    }
    this.form.patchValue({
      code: editData.code,
      name: editData.name ?? '',
      endpointType: editData.endpointType,
      baseUrl: editData.baseUrl,
      path: editData.path ?? '',
      httpMethod: editData.httpMethod,
      contentType: editData.contentType ?? '',
      headerTemplate: editData.headerTemplate ?? '',
      requestTemplate: editData.requestTemplate ?? '',
      responseExtract: editData.responseExtract ?? '',
      resultCheck: editData.resultCheck ?? '',
      authType: editData.authType ?? '',
      authUsername: editData.authUsername ?? '',
      apiKeyHeader: editData.apiKeyHeader ?? '',
      // credentialEnc KHÔNG bao giờ được trả về — để trống là giữ nguyên bí mật cũ.
      credentialEnc: '',
      retry: editData.retry ?? 0,
      cacheTtlSec: editData.cacheTtlSec ?? 0,
      valueField: editData.valueField ?? '',
      labelField: editData.labelField ?? '',
      active: editData.active,
    });
  }

  /** Điểm nội bộ: khóa và xóa ô xác thực, bắt buộc cặp trường giá trị/nhãn. */
  private applyTypeRules(endpointType: string | null): void {
    const internal = isInternalLookup(endpointType);
    const lookup = isLookup(endpointType);
    this.isInternal.set(internal);
    this.isLookupType.set(lookup);

    const { authType, authUsername, apiKeyHeader, credentialEnc, valueField, labelField } = this.form.controls;

    for (const control of [authType, authUsername, apiKeyHeader, credentialEnc]) {
      if (internal) {
        control.setValue('');
        control.disable({ emitEvent: false });
      } else if (!this.isView) {
        // Xem: giữ khóa hết — form.disable() ở ngOnInit không được bật lại khi đổi loại.
        control.enable({ emitEvent: false });
      }
    }
    // Điểm bên thứ 3 không có "theo phiên": trống (thêm mới, hàng cũ chưa khai, vừa đổi từ Nội bộ)
    // hiện là "Không xác thực" cho ô chọn khỏi trống.
    if (!internal && (authType.value ?? '') === '') {
      authType.setValue(ENDPOINT_AUTH_NONE, { emitEvent: false });
    }
    this.applyAuthRules();

    for (const control of [valueField, labelField]) {
      control.setValidators(lookup ? [Validators.required, maxBytes(ENDPOINT_CONFIG_LIMITS.valueField)] : []);
      control.updateValueAndValidity({ emitEvent: false });
    }

    // Ô Cache chỉ hiện với 2 loại LOOKUP. Ô ẩn mà còn giá trị sai (vd -5 nhập trước khi đổi sang "Gửi đi")
    // vẫn làm form invalid -> bấm Lưu im lặng. Khóa luôn ô ẩn; payload tự gửi 0 cho điểm gửi đi.
    const { cacheTtlSec } = this.form.controls;
    if (!lookup) {
      cacheTtlSec.disable({ emitEvent: false });
    } else if (!this.isView) {
      cacheTtlSec.enable({ emitEvent: false });
    }
  }

  /**
   * Ô xác thực theo kiểu (PM-638): ô ẩn bị khóa để không chặn Lưu bằng lỗi người dùng không nhìn thấy,
   * và {@link buildPayload} không gửi giá trị của nó.
   */
  private applyAuthRules(): void {
    const internal = isInternalLookup(this.form.controls.endpointType.value);
    const fields = internal ? authFieldsFor(null) : authFieldsFor(this.form.controls.authType.value);
    this.authFields.set(fields);
    if (internal || this.isView) {
      // Nội bộ: applyTypeRules đã khóa cả khối. Xem: giữ khóa hết.
      return;
    }
    const { authUsername, apiKeyHeader, credentialEnc } = this.form.controls;
    const pairs = [
      [authUsername, fields.username],
      [apiKeyHeader, fields.apiKeyHeader],
      [credentialEnc, fields.credential],
    ] as const;
    for (const [control, visible] of pairs) {
      if (visible) {
        control.enable({ emitEvent: false });
      } else {
        control.disable({ emitEvent: false });
      }
    }
  }

  handleSubmit(): void {
    if (this.isView) {
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const payload = this.buildPayload();

    this.submitting.set(true);
    const request =
      this.isEdit && this.editData
        ? this.service.update({ ...payload, id: this.editData.id })
        : this.service.create(payload);

    request.subscribe({
      next: (result) => {
        this.submitting.set(false);
        this.dialogRef.close(result);
      },
      // Lỗi backend đã được AppInterceptor của app hiện toast — tự hiện thêm là báo 2 lần.
      error: () => this.submitting.set(false),
    });
  }

  /** Ô xác thực gửi đi: điểm nội bộ gửi rỗng; ô bị ẩn theo kiểu xác thực gửi rỗng (PM-638). */
  private authPayload(
    raw: ReturnType<typeof this.form.getRawValue>,
    internal: boolean,
    fields: ReturnType<typeof authFieldsFor>,
  ): Pick<EndpointConfigRequest, 'authType' | 'authUsername' | 'apiKeyHeader'> {
    return {
      // getRawValue trả cả ô đã khóa: điểm nội bộ phải gửi rỗng, không gửi giá trị cũ còn sót.
      authType: internal ? null : raw.authType || null,
      authUsername: fields.username ? (raw.authUsername ?? '') : '',
      apiKeyHeader: fields.apiKeyHeader ? (raw.apiKeyHeader ?? '') : '',
    };
  }

  private buildPayload(): EndpointConfigRequest {
    const raw = this.form.getRawValue();
    const internal = isInternalLookup(raw.endpointType);
    const lookup = isLookup(raw.endpointType);
    // getRawValue trả cả ô đã ẩn/khóa: chỉ gửi ô đúng với kiểu xác thực đang chọn (PM-638).
    const fields = internal ? authFieldsFor(null) : authFieldsFor(raw.authType);

    const payload: EndpointConfigRequest = {
      code: raw.code ?? '',
      name: raw.name ?? '',
      endpointType: raw.endpointType ?? '',
      baseUrl: raw.baseUrl ?? '',
      path: raw.path ?? '',
      httpMethod: raw.httpMethod ?? '',
      contentType: blankToNull(raw.contentType),
      headerTemplate: blankToNull(raw.headerTemplate),
      requestTemplate: blankToNull(raw.requestTemplate),
      responseExtract: blankToNull(raw.responseExtract),
      resultCheck: blankToNull(raw.resultCheck),
      // Không có ô trên màn: chở nguyên giá trị đang có, không thì backend ghi đè thành rỗng.
      filePartName: this.editData?.filePartName ?? null,
      signingEnabled: this.editData?.signingEnabled ?? null,
      idempotencyEnabled: this.editData?.idempotencyEnabled ?? null,
      ...this.authPayload(raw, internal, fields),
      retry: raw.retry ?? 0,
      // Cache chỉ có nghĩa với 2 loại LOOKUP (có kết quả để giữ lại); điểm GỬI ĐI mà mang 600 mặc
      // định là rác dữ liệu.
      cacheTtlSec: lookup ? (raw.cacheTtlSec ?? 0) : 0,
      valueField: lookup ? (raw.valueField ?? '') : '',
      labelField: lookup ? (raw.labelField ?? '') : '',
      active: raw.active ?? ENDPOINT_CONFIG_ACTIVE,
    };

    // Chỉ gửi bí mật khi người dùng thật sự nhập — gửi rỗng là backend giữ bí mật cũ.
    if (fields.credential && raw.credentialEnc?.trim()) {
      payload.credentialEnc = raw.credentialEnc.trim();
    }

    return payload;
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }
}

/** Ô trống (kể cả chỉ khoảng trắng) -> null: cột CLOB/VARCHAR rỗng nghĩa là "không dùng", không phải chuỗi rỗng. */
function blankToNull(value: string | null | undefined): string | null {
  return value?.trim() ? value : null;
}
