import { scalarText } from '@utils/scalar-text';
import { CDK_DRAG_CONFIG, type DragDropConfig } from '@angular/cdk/drag-drop';
import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { FormArray, FormBuilder, FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmTextDirective,
  CmmTextareaDirective,
  StatusBadgeDirective,
  ToastService,
} from '@cdtnn-core/ui';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import {
  validateConditionExpression,
  validateDefaultExpression,
} from '@features/document-dynamic/utils/document-field-dependency.util';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DialogService, DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { Tab, TabList, TabPanel, TabPanels, Tabs } from 'primeng/tabs';
import { TooltipModule } from 'primeng/tooltip';
import { catchError, forkJoin, map, of } from 'rxjs';
import type { DocFieldKeyDto } from '../../../doc-field-key/dto/doc-field-key.dto';
import { DocFieldKeyService } from '../../../doc-field-key/services/doc-field-key.service';
import { ConfirmExitDialogComponent } from '../../../doc-type/components/confirm-exit-dialog/confirm-exit-dialog.component';
import { DOC_TYPE_TABS } from '../../../doc-type/constants/doc-type.const';
import {
  DocType,
  DocTypeConfigRequest,
  DocTypeFormDialogData,
  DocTypeRequest,
} from '../../../doc-type/dto/doc-type.dto';
import { DocTypeService } from '../../../doc-type/services/doc-type.service';
import { isLookup } from '../../../endpoint-config/constants/endpoint-config.const';
import type { EndpointConfig } from '../../../endpoint-config/dto/endpoint-config.dto';
import { EndpointConfigService } from '../../../endpoint-config/services/endpoint-config.service';
import { DocTypeConfigDraftStore } from '../../store/doc-type-config-draft.store';

import { DocTypeTabBehaviourComponent } from './tabs/doc-type-tab-behaviour.component';
import { DocTypeTabFieldsComponent } from './tabs/doc-type-tab-fields.component';
import { DocTypeTabGridsComponent } from './tabs/doc-type-tab-grids.component';
import { DocTypeTabListColsComponent } from './tabs/doc-type-tab-listcols.component';
import { DocTypeTabLookupsComponent } from './tabs/doc-type-tab-lookups.component';
import { DocTypeTabRulesComponent } from './tabs/doc-type-tab-rules.component';
import { DocTypeTabSectionsComponent } from './tabs/doc-type-tab-sections.component';
import { DocTypeTabTemplateComponent } from './tabs/doc-type-tab-template.component';

/** 5 cột thông tin chung (tab 1, chỉ đọc) — không bao giờ nằm trong payload "Lưu cấu hình". */
const GENERAL_INFO_KEYS = ['code', 'name', 'description', 'numberingRule', 'status'] as const;

type NumberingRuleForm = FormGroup<{
  value: FormControl<string>;
  order: FormControl<number | null>;
}>;

/** Hình dạng chung của MỘT dòng AP_DOMAIN — dùng cho cả nguyên tắc sinh số lẫn nguồn chọn trường. */
interface ApDomainOptionRow {
  value?: unknown;
  code?: unknown;
  name?: unknown;
  label?: unknown;
}

/** `PageableResponse<ApDomainDto>` (`content`) hoặc các hình dạng gói dữ liệu khác đã gặp. */
interface ApDomainSearchResponse {
  data?: ApDomainOptionRow[];
  content?: ApDomainOptionRow[];
  result?: ApDomainOptionRow[];
}

/**
 * Popup cấu hình ĐẦY ĐỦ (9 tab) của "Danh mục chứng từ" — chỉ dùng ở màn
 * `Hệ thống → Danh mục chứng từ` (`doc-type-config`). Màn `Danh mục → Danh mục chứng từ` gốc
 * (`doc-type`) KHÔNG dùng component này — giữ nguyên popup 4 trường ban đầu của nó.
 */
@Component({
  selector: 'cdtnn-doc-type-config-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    Tabs,
    TabList,
    Tab,
    TabPanels,
    TabPanel,
    TooltipModule,
    CmmHeadingDirective,
    CmmInputText,
    ConfigSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CmmTextareaDirective,
    StatusBadgeDirective,
    DocTypeTabBehaviourComponent,
    DocTypeTabSectionsComponent,
    DocTypeTabFieldsComponent,
    DocTypeTabGridsComponent,
    DocTypeTabRulesComponent,
    DocTypeTabLookupsComponent,
    DocTypeTabTemplateComponent,
    DocTypeTabListColsComponent,
  ],
  providers: [
    DocTypeConfigDraftStore,
    DialogService,
    // Bóng kéo-thả (`cdk-drag-preview`) mặc định z-index 1000 — thấp hơn popup modal (≥ 1100) nên bị
    // popup che mất. Nâng lên trên mọi lớp của PrimeNG cho các tab bên trong.
    { provide: CDK_DRAG_CONFIG, useValue: { zIndex: 10000 } satisfies DragDropConfig },
  ],
  templateUrl: './doc-type-config-dialog.component.html',
  styleUrl: './doc-type-config-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocTypeConfigDialogComponent implements OnInit {
  // ============================================================
  // DEPENDENCIES
  // ============================================================

  private readonly fb = inject(FormBuilder);
  private readonly service = inject(DocTypeService);
  private readonly docFieldKeyService = inject(DocFieldKeyService);
  private readonly endpointConfigService = inject(EndpointConfigService);
  readonly store = inject(DocTypeConfigDraftStore);

  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(DialogService);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);

  // ============================================================
  // DIALOG DATA
  // ============================================================

  private readonly dialogData = this.dialogConfig.data as DocTypeFormDialogData | undefined;

  readonly initialMode = this.dialogData?.mode ?? 'add';
  readonly editData = this.dialogData?.editData;

  readonly isView = signal(this.initialMode === 'view');
  readonly isEdit = signal(this.initialMode === 'edit');

  readonly submitting = signal(false);
  readonly loadingOptions = signal(true);
  readonly hasUnsavedChanges = signal(false);

  readonly activeTab = signal<string>('gen');
  readonly tabs = DOC_TYPE_TABS;

  readonly codeDuplicate = signal(false);
  readonly duplicateCodeValue = signal('');

  readonly numberingExpanded = signal(false);
  readonly numberingSubmitAttempted = signal(false);
  readonly loadingNumberingOptions = signal(false);
  private numberingOptionsLoaded = false;
  private numberingOptionsLoading = false;
  readonly numberingRuleOptions = signal<{ label: string; value: string }[]>([]);

  readonly statusOptions = this.dialogData?.statusOptions ?? [];

  get title(): string {
    switch (this.initialMode) {
      case 'view':
        // "Xem chứng từ: {tên}" — khoá riêng của popup 9 tab, không đụng `form.viewTitle` của popup 4 trường.
        return 'docType.configForm.viewTitle';
      case 'edit':
        // Popup 9-tab này dùng khoá riêng `configForm.editTitle` — khác popup 4-trường
        // (`doc-type-form-dialog`) vẫn dùng `form.editTitle` chung, để đổi tiêu đề một
        // bên không kéo theo bên kia.
        return 'docType.configForm.editTitle';
      default:
        return 'docType.form.addTitle';
    }
  }

  // ============================================================
  // FORM (tab "Thông tin chung")
  // ============================================================

  readonly form = this.fb.group({
    code: this.fb.nonNullable.control(
      { value: '', disabled: this.initialMode === 'edit' },
      { validators: [Validators.required, Validators.maxLength(50), Validators.pattern(/^\S+$/)] },
    ),
    name: this.fb.nonNullable.control('', { validators: [Validators.required, Validators.maxLength(100)] }),
    numberingRules: this.fb.array<FormGroup<{ value: FormControl<string>; order: FormControl<number | null> }>>([]),
    description: this.fb.nonNullable.control('', { validators: [Validators.maxLength(500)] }),
    status: this.fb.nonNullable.control(1, { validators: [Validators.required] }),
  });

  private initialFormValue = '';

  get numberingRules(): FormArray<NumberingRuleForm> {
    return this.form.controls.numberingRules;
  }

  get numberingRulePreview(): string {
    const values = this.numberingRules.controls
      .map((c) => String(c.controls.value.value ?? '').trim())
      .filter((v) => !!v);
    return values.length ? values.map((value) => this.numberingToken(value)).join('/') : '';
  }

  private numberingToken(value: string): string {
    const trimmed = value.trim();
    return trimmed.startsWith('{') && trimmed.endsWith('}') ? trimmed : `{${trimmed}}`;
  }

  private numberingControlValue(value: string): string {
    const trimmed = value.trim();
    return trimmed.startsWith('{') && trimmed.endsWith('}') ? trimmed.slice(1, -1) : trimmed;
  }

  /** Chế độ Xem — hiển thị Label/Value thuần, đọc thẳng `editData` (không qua control disabled). */
  displayText(value?: string | null): string {
    return (value ?? '').toString().trim() || '—';
  }

  get isCodeDuplicate(): boolean {
    return this.codeDuplicate();
  }

  get isCodeRequiredError(): boolean {
    if (this.isView()) {
      return false;
    }
    const control = this.form.controls.code;
    return control.hasError('required') && (control.touched || this.numberingSubmitAttempted());
  }

  get shouldShowNumberingRuleError(): boolean {
    if (this.isView()) {
      return false;
    }
    if (!this.numberingSubmitAttempted()) {
      return false;
    }
    if (this.numberingRules.length === 0) {
      return true;
    }
    return this.numberingRules.controls.some((_, i) => this.isNumberingValueInvalid(i));
  }

  // ============================================================
  // INIT
  // ============================================================

  ngOnInit(): void {
    forkJoin({
      fieldKeys: this.docFieldKeyService.listActive(),
      // Điểm kết nối của "Lấy dữ liệu ngoài": INTERNAL_LOOKUP (nội bộ) HOẶC EXTERNAL_LOOKUP (bên thứ 3), không phải
      // EXTERNAL_SEND (§4.7, nới 30/09/2026). Lọc ở FE vì API `active` chỉ nhận MỘT loại.
      endpoints: this.endpointConfigService
        .active()
        .pipe(map((endpoints) => endpoints.filter((endpoint) => isLookup(endpoint.endpointType)))),
      // "Nguồn chọn" (tab Trường trên form) — danh mục dùng chung AP_DOMAIN(TYPE=FIELD_SOURCE_KIND),
      // không hardcode ở FE nữa (đổi/thêm lựa chọn chỉ cần sửa ở màn Danh mục dùng chung).
      sourceKinds: this.service.activeApDomains('FIELD_SOURCE_KIND'),
      // "Điều khiển" (tab Trường trên form) — cũng từ AP_DOMAIN(TYPE=FIELD_WIDGET) để thêm kiểu ô mới không phải sửa code.
      // Chưa seed hoặc gọi lỗi thì tab dùng hằng WIDGET_OPTIONS làm mặc định — không chặn việc mở popup.
      widgets: this.service.activeApDomains('FIELD_WIDGET').pipe(catchError(() => of([]))),
    }).subscribe({
      next: ({
        fieldKeys,
        endpoints,
        sourceKinds,
        widgets,
      }: {
        fieldKeys: DocFieldKeyDto[];
        endpoints: EndpointConfig[];
        sourceKinds: unknown;
        widgets: unknown;
      }) => {
        this.store.init(
          this.initialMode,
          this.editData,
          fieldKeys,
          endpoints,
          this.toOptionList(sourceKinds),
          this.toOptionList(widgets),
        );
        this.loadingOptions.set(false);
      },
      error: () => {
        this.store.init(this.initialMode, this.editData, [], [], []);
        this.loadingOptions.set(false);
      },
    });

    this.applyInitialFormData();

    if (this.initialMode === 'view') {
      this.form.disable();
    }

    this.initialFormValue = JSON.stringify(this.form.getRawValue());

    this.form.controls.code.valueChanges.subscribe((value) => {
      const sanitized = String(value ?? '').replace(/\s/g, '');
      if (value !== sanitized) {
        this.form.controls.code.setValue(sanitized, { emitEvent: false });
      }
      if (this.codeDuplicate()) {
        this.clearCodeDuplicateError();
      }
    });

    this.form.valueChanges.subscribe(() => {
      const current = JSON.stringify(this.form.getRawValue());
      this.hasUnsavedChanges.set(current !== this.initialFormValue);
    });
  }

  private applyInitialFormData(): void {
    const data = this.editData;
    if (!data) {
      this.form.patchValue({ code: '', name: '', description: '', status: 1 });
      this.numberingRules.clear();
      this.numberingExpanded.set(false);
      this.clearCodeDuplicateError();
      return;
    }

    this.form.patchValue({
      code: this.initialMode === 'copy' ? '' : (data.code ?? ''),
      name: this.initialMode === 'copy' ? `${data.name} (bản sao)` : (data.name ?? ''),
      description: this.initialMode === 'copy' ? '' : (data.description ?? ''),
      status: this.initialMode === 'copy' ? 1 : (data.status ?? 1),
    });
    this.clearCodeDuplicateError();

    if (data.numberingRule) {
      this.loadInitialNumberingRules(data.numberingRule);
    } else if (this.initialMode === 'edit') {
      this.numberingExpanded.set(true);
      this.numberingRules.push(this.createNumberingRow('', 1));
      this.loadApDomains();
    }
  }

  private createNumberingRow(value: string, order: number | null = this.numberingRules.length + 1): NumberingRuleForm {
    return this.fb.group({
      value: this.fb.nonNullable.control(value, { validators: [Validators.required] }),
      order: this.fb.control<number | null>(order),
    });
  }

  private loadInitialNumberingRules(numberingRule: unknown): void {
    this.numberingRules.clear();
    let values: string[] = [];
    if (Array.isArray(numberingRule)) {
      values = numberingRule.map((value) => this.numberingControlValue(String(value)));
    } else if (typeof numberingRule === 'string' && numberingRule.trim()) {
      try {
        const parsed = JSON.parse(numberingRule.trim());
        values = Array.isArray(parsed)
          ? parsed.map((value) => this.numberingControlValue(String(value)))
          : [this.numberingControlValue(String(parsed))];
      } catch {
        values = numberingRule
          .split('/')
          .map((value) => this.numberingControlValue(value))
          .filter((value) => !!value);
      }
    }
    values.forEach((v, i) => {
      this.numberingRules.push(this.createNumberingRow(v, i + 1));
    });
    if (this.numberingRules.length > 0) {
      this.numberingExpanded.set(true);
      this.loadApDomains();
    } else if (this.initialMode === 'edit') {
      this.numberingExpanded.set(true);
      this.numberingRules.push(this.createNumberingRow('', 1));
      this.loadApDomains();
    }
  }

  getNumberingControl(index: number): FormControl<string> {
    return this.numberingRules.at(index).controls.value;
  }

  isNumberingValueInvalid(index: number): boolean {
    if (this.isView()) {
      return false;
    }
    if (!this.numberingSubmitAttempted()) {
      return false;
    }
    const control = this.numberingRules.at(index)?.controls.value;
    if (!control) {
      return false;
    }
    const value = control.value;
    return value === null || value === undefined || !String(value).trim();
  }

  private renumberNumberingRules(): void {
    this.numberingRules.controls.forEach((control, i) => {
      control.controls.order.setValue(i + 1, { emitEvent: false });
    });
  }

  private loadApDomains(): void {
    if (this.numberingOptionsLoaded && this.numberingRuleOptions().length > 0) {
      return;
    }
    if (this.numberingOptionsLoading) {
      return;
    }
    this.numberingOptionsLoading = true;
    this.loadingNumberingOptions.set(true);
    this.service.activeApDomains('NUMBERING_RULE').subscribe({
      next: (response: unknown) => {
        const data = this.extractArray(response);
        const options = data
          .map((item) => {
            const rawToken = scalarText(item.value ?? item.code).trim();
            const value = this.numberingControlValue(rawToken);
            const name = (scalarText(item.name ?? item.label) || rawToken).trim();
            return { label: name ? `${this.numberingToken(value)} – ${name}` : this.numberingToken(value), value };
          })
          .filter((item) => !!item.value);
        this.numberingRuleOptions.set(options);
        this.numberingOptionsLoaded = true;
        this.numberingOptionsLoading = false;
        this.loadingNumberingOptions.set(false);
      },
      error: () => {
        this.numberingOptionsLoading = false;
        this.numberingOptionsLoaded = false;
        this.loadingNumberingOptions.set(false);
        this.numberingRuleOptions.set([]);
      },
    });
  }

  /** AP_DOMAIN → `{value,label}` cho select đơn giản (khác `numberingRuleOptions`: không bọc token `{}`). */
  private toOptionList(response: unknown): { value: string; label: string }[] {
    return this.extractArray(response)
      .map((item) => {
        const value = scalarText(item.value ?? item.code).trim();
        const label = (scalarText(item.name ?? item.label) || value).trim();
        return { value, label };
      })
      .filter((item) => !!item.value);
  }

  private extractArray(response: unknown): ApDomainOptionRow[] {
    if (Array.isArray(response)) {
      return response as ApDomainOptionRow[];
    }
    if (response && typeof response === 'object') {
      const obj = response as ApDomainSearchResponse;
      if (Array.isArray(obj.data)) {
        return obj.data;
      }
      if (Array.isArray(obj.content)) {
        return obj.content;
      }
      if (Array.isArray(obj.result)) {
        return obj.result;
      }
    }
    return [];
  }

  handleAddNumberingComponent(): void {
    if (this.isView()) {
      return;
    }
    this.numberingSubmitAttempted.set(false);
    this.numberingExpanded.set(true);
    this.numberingRules.push(this.createNumberingRow('', this.numberingRules.length + 1));
    this.loadApDomains();
  }

  handleRemoveNumberingComponent(index: number): void {
    if (this.isView()) {
      return;
    }
    if (index < 0 || index >= this.numberingRules.length) {
      return;
    }
    this.numberingRules.removeAt(index);
    this.renumberNumberingRules();
    if (this.numberingRules.length === 0) {
      this.numberingExpanded.set(false);
    }
  }

  private markNumberingRulesAsTouched(): void {
    this.numberingRules.controls.forEach((control) => {
      control.controls.value.markAsTouched();
      control.controls.value.markAsDirty();
      control.controls.value.updateValueAndValidity();
      control.controls.order.markAsTouched();
    });
    this.numberingRules.updateValueAndValidity();
  }

  private clearCodeDuplicateError(): void {
    this.codeDuplicate.set(false);
    this.duplicateCodeValue.set('');
  }

  private showCodeDuplicateError(code: string): void {
    this.codeDuplicate.set(true);
    this.duplicateCodeValue.set(code);
    this.form.controls.code.markAsTouched();
  }

  private isDuplicateCodeError(error: HttpErrorResponse, detail: string): boolean {
    const normalized = detail.toLowerCase().trim();
    if (error?.status === 409) {
      return true;
    }
    return (
      normalized.includes('đã tồn tại') ||
      normalized.includes('da ton tai') ||
      normalized.includes('tồn tại') ||
      normalized.includes('duplicate') ||
      normalized.includes('already exist') ||
      normalized.includes('code.duplicate')
    );
  }

  // ============================================================
  // TABS
  // ============================================================

  selectTab(id: string): void {
    this.activeTab.set(id);
  }

  /**
   * Số đếm trên chip của tab (§4): khối · trường · lưới · luật · cấu hình lấy dữ liệu · dòng ánh xạ mẫu in, cập nhật
   * ngay khi thêm/bớt. Tab khác (Thông tin chung, Hành vi, Màn danh sách) không có chip.
   */
  tabCount(tabId: string): number | null {
    const draft = this.store.getDraft();
    switch (tabId) {
      case 'sec':
        return draft.sections?.length ?? 0;
      case 'fld':
        return draft.fields?.length ?? 0;
      case 'grd':
        return draft.grids?.length ?? 0;
      case 'rul':
        return draft.rules?.length ?? 0;
      case 'lkp':
        return draft.lookups?.length ?? 0;
      case 'tpl':
        return draft.templateFields?.length ?? 0;
      default:
        return null;
    }
  }

  // ============================================================
  // SUBMIT
  // ============================================================

  /**
   * Chặn trùng TRƯỚC khi gửi — khớp 3 luật backend đã có ở `DocTypeGridSync`/`DocTypeFieldSync`
   * (`docType.grid.validation.duplicateKey`, `docType.field.validation.duplicateHeaderKey`,
   * `docType.field.validation.duplicateGridColumn`), nhưng kiểm ở đây để người dùng thấy lỗi
   * tiếng Việt ngay tại đúng tab, thay vì một câu ORA-00001 thô sau khi đã gọi API.
   *
   * Trả về `{ tabId, messageKey, params }` của lỗi ĐẦU TIÊN gặp, hoặc `null` nếu sạch.
   */
  private findDuplicateConfigError(): { tabId: string; messageKey: string; params?: Record<string, string> } | null {
    const draft = this.store.getDraft();

    const grids = (draft.grids || []).filter((g) => !!g.gridKey?.trim());
    const seenGridKeys = new Set<string>();
    for (const g of grids) {
      const key = g.gridKey.trim().toUpperCase();
      if (seenGridKeys.has(key)) {
        return { tabId: 'grd', messageKey: 'docType.validation.duplicateGridKey', params: { key: g.gridKey } };
      }
      seenGridKeys.add(key);
    }

    const headerKeys = (draft.fields || [])
      .map((f) => f.fieldKey?.trim().toUpperCase())
      .filter((k): k is string => !!k);
    const seenHeader = new Set<string>();
    for (const key of headerKeys) {
      if (seenHeader.has(key)) {
        return { tabId: 'fld', messageKey: 'docType.validation.duplicateHeaderKey', params: { key } };
      }
      seenHeader.add(key);
    }

    for (const g of grids) {
      const seenInGrid = new Set<string>();
      for (const col of g.cols || []) {
        const key = col?.trim().toUpperCase();
        if (!key) {
          continue;
        }
        if (seenInGrid.has(key)) {
          return {
            tabId: 'grd',
            messageKey: 'docType.validation.duplicateGridColumn',
            params: { grid: g.gridKey, key: col },
          };
        }
        seenInGrid.add(key);
      }
    }

    return null;
  }

  /** Placeholder mẫu in phải DUY NHẤT trong chứng từ (§4.8) — backend chặn bằng lỗi trùng khoá, ở đây báo sớm đúng tab. */
  private findTemplateConfigError(): { tabId: string; messageKey: string; params: Record<string, string> } | null {
    const seen = new Set<string>();
    for (const row of this.store.getDraft().templateFields || []) {
      const placeholder = row.placeholder?.trim();
      if (!placeholder) {
        continue;
      }
      if (seen.has(placeholder)) {
        return { tabId: 'tpl', messageKey: 'docType.validation.duplicatePlaceholder', params: { key: placeholder } };
      }
      seen.add(placeholder);
    }
    return null;
  }

  /** Tham số có tên phải có MỘT trong hai: "Lấy từ trường" hoặc "Hằng số" (DB có CHECK, §4.4). */
  private findParamConfigError(): { tabId: string; messageKey: string; params: Record<string, string> } | null {
    const draft = this.store.getDraft();
    type ParamLike = { paramName: string; fromFieldKey?: string | null; fixedValue?: string | null };
    const incomplete = (params: ParamLike[] | undefined): ParamLike | undefined =>
      (params ?? []).find((p) => !!p.paramName.trim() && !!p.fromFieldKey?.trim() === !!p.fixedValue?.trim());
    for (const field of draft.fields || []) {
      const bad = incomplete(field.params);
      if (bad) {
        return { tabId: 'fld', messageKey: 'docType.validation.paramSourceRequired', params: { key: bad.paramName } };
      }
    }
    for (const grid of draft.grids || []) {
      const bad = incomplete(grid.params);
      if (bad) {
        return { tabId: 'grd', messageKey: 'docType.validation.paramSourceRequired', params: { key: bad.paramName } };
      }
    }
    return null;
  }

  /**
   * Cấu hình lấy dữ liệu ngoài chưa chọn điểm kết nối: backend bỏ im lặng dòng thiếu điểm kết nối nên phải
   * chặn ở đây, không thì cấu hình "biến mất" sau khi lưu.
   */
  private findLookupConfigError(): { tabId: string; messageKey: string; params: Record<string, string> } | null {
    const missing = (this.store.getDraft().lookups || []).find((lookup) => !lookup.endpointCode?.trim());
    return missing
      ? { tabId: 'lkp', messageKey: 'docType.validation.lookupEndpointRequired', params: { key: missing.triggerField } }
      : null;
  }

  /** Luật `COMPARE` phải có đủ toán tử và trường so sánh, không thì không có gì để so. */
  private findRuleConfigError(): { tabId: string; messageKey: string; params: Record<string, string> } | null {
    const incomplete = (this.store.getDraft().rules || []).find(
      (rule) => rule.ruleKind === 'COMPARE' && !(rule.compareOp && rule.compareField),
    );
    return incomplete
      ? { tabId: 'rul', messageKey: 'docType.validation.compareIncomplete', params: { key: incomplete.fieldKey } }
      : null;
  }

  /** Chặn lưu biểu thức sai ngay tại màn cấu hình thay vì để runtime âm thầm bỏ qua. */
  private findExpressionConfigError(): { tabId: string; messageKey: string; params: Record<string, string> } | null {
    const draft = this.store.getDraft();
    for (const section of draft.sections || []) {
      const detail = validateConditionExpression(section.visibleWhen);
      if (detail) {
        return {
          tabId: 'sec',
          messageKey: 'docType.validation.invalidExpression',
          params: { key: section.sectionCode, property: 'VISIBLE_WHEN', detail },
        };
      }
    }
    for (const grid of draft.grids || []) {
      const detail = validateConditionExpression(grid.visibleWhen);
      if (detail) {
        return {
          tabId: 'grd',
          messageKey: 'docType.validation.invalidExpression',
          params: { key: grid.gridKey, property: 'VISIBLE_WHEN', detail },
        };
      }
    }
    for (const field of draft.fields || []) {
      const expressions: [string, string | null][] = [
        ['VISIBLE_WHEN', validateConditionExpression(field.visibleWhen)],
        ['READONLY_WHEN', validateConditionExpression(field.readonlyWhen, true)],
        ['DEFAULT_EXPR', validateDefaultExpression(field.defaultExpr)],
      ];
      const invalid = expressions.find(([, detail]) => !!detail);
      if (invalid) {
        return {
          tabId: 'fld',
          messageKey: 'docType.validation.invalidExpression',
          params: { key: field.fieldKey, property: invalid[0], detail: invalid[1] ?? '' },
        };
      }
    }
    return null;
  }

  handleSubmit(): void {
    if (this.isView()) {
      this.handleCancel();
      return;
    }

    // Chặn double-submit (double-click / double-tap) — nếu request trước còn đang chạy thì bỏ qua.
    if (this.submitting()) {
      return;
    }

    // Cấu hình chứng từ ĐÃ CÓ: tab "Thông tin chung" chỉ đọc nên KHÔNG kiểm tra/ghi lại form của nó
    // (cau-hinh-chung-tu.md §4.1, §5). Chỉ gửi phần cấu hình.
    if (this.isEdit() && this.editData?.docTypeId) {
      this.submitConfig(this.editData.docTypeId);
      return;
    }

    this.numberingSubmitAttempted.set(true);

    const codeControl = this.form.controls.code;
    const code = String(codeControl.value ?? '')
      .trim()
      .replace(/\s/g, '');
    if (codeControl.value !== code) {
      codeControl.setValue(code, { emitEvent: false });
    }
    this.clearCodeDuplicateError();

    if (!code) {
      codeControl.markAsTouched();
      this.form.markAllAsTouched();
      this.activeTab.set('gen');
      return;
    }

    if (
      this.numberingRules.length === 0 ||
      this.numberingRules.controls.some((_, i) => this.isNumberingValueInvalid(i))
    ) {
      this.markNumberingRulesAsTouched();
      this.activeTab.set('gen');
      return;
    }

    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.activeTab.set('gen');
      return;
    }

    this.numberingSubmitAttempted.set(false);

    const raw = this.form.getRawValue();
    const numberingRules = this.numberingRules.controls.map((c) => String(c.controls.value.value ?? '').trim());

    this.store.patchHeader({
      code,
      name: String(raw.name ?? '').trim(),
      description: String(raw.description ?? '').trim(),
      numberingRule: numberingRules.map((value) => this.numberingToken(value)).join('/'),
      status: raw.status ?? 1,
    });
    if (this.reportConfigError()) {
      return;
    }

    const payload: DocTypeRequest = { ...this.store.getDraft() };

    this.submitting.set(true);

    this.service.create(payload).subscribe({
      next: (result: DocType) => {
        this.submitting.set(false);
        this.clearCodeDuplicateError();
        this.hasUnsavedChanges.set(false);
        this.dialogRef.close(result);
      },
      error: (error: HttpErrorResponse) => {
        this.submitting.set(false);
        const detail = String(error?.error?.detail ?? error?.error?.message ?? error?.error?.error ?? '').trim();
        if (this.isDuplicateCodeError(error, detail)) {
          this.showCodeDuplicateError(code);
          this.activeTab.set('gen');
        }
      },
    });
  }

  /**
   * Lưu cấu hình: gửi `PUT /doc-type/update-config` CHỈ với phần cấu hình. Thông tin chung lấy từ Danh
   * mục chứng từ nên không đi theo request — backend cũng chặn nếu có ai gọi thẳng API với giá trị khác.
   */
  private submitConfig(docTypeId: number): void {
    if (this.reportConfigError()) {
      return;
    }

    this.submitting.set(true);
    this.service.updateConfig(this.toConfigPayload(docTypeId)).subscribe({
      next: (result: DocType) => {
        this.submitting.set(false);
        this.dialogRef.close(result);
      },
      // AppInterceptor hiện lỗi backend; popup giữ nguyên bản nháp để người dùng sửa tiếp.
      error: () => this.submitting.set(false),
    });
  }

  private toConfigPayload(docTypeId: number): DocTypeConfigRequest {
    const payload: Record<string, unknown> = { ...this.store.getDraft() };
    for (const key of GENERAL_INFO_KEYS) {
      delete payload[key];
    }
    return { ...payload, docTypeId } as DocTypeConfigRequest;
  }

  /** Lỗi cấu hình đầu tiên (trùng khoá, biểu thức sai…): chuyển sang đúng tab + toast. `true` nếu có lỗi. */
  private reportConfigError(): boolean {
    const error =
      this.findDuplicateConfigError() ??
      this.findExpressionConfigError() ??
      this.findRuleConfigError() ??
      this.findLookupConfigError() ??
      this.findParamConfigError() ??
      this.findTemplateConfigError();
    if (!error) {
      return false;
    }
    this.activeTab.set(error.tabId);
    this.toastService.error(this.translate.instant(error.messageKey, error.params));
    return true;
  }

  handleCancel(): void {
    if (this.isView()) {
      this.dialogRef.close(null);
      return;
    }
    // Chưa sửa gì ở tab nào (form tab 1 lẫn bản nháp của 8 tab cấu hình) thì đóng thẳng, không hỏi.
    // Chứng từ đã có: tab 1 chỉ đọc nên chỉ bản nháp cấu hình mới có thể "chưa lưu".
    const dirty = this.isEdit() ? this.store.isDirty() : this.hasUnsavedChanges() || this.store.isDirty();
    if (!dirty) {
      this.dialogRef.close(null);
      return;
    }
    const confirmRef = this.dialogService.open(ConfirmExitDialogComponent, {
      header: '',
      width: '400px',
      modal: true,
      closable: false,
      dismissableMask: false,
    });
    confirmRef?.onClose.subscribe((confirmed: boolean) => {
      if (confirmed) {
        this.dialogRef.close(null);
      }
    });
  }
}
