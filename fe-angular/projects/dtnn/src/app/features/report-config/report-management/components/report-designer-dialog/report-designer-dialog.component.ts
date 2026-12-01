import { CommonModule } from '@angular/common';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  inject,
  Injector,
  OnInit,
  signal,
  ViewChild,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmCheckboxComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTabComponent,
  CmmTabListComponent,
  CmmTabPanelComponent,
  CmmTabPanelsComponent,
  CmmTabsComponent,
  CmmTextDirective,
  CmmTextareaDirective,
  ToastService,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { focusElement } from '@utils/focus-form-field';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { ApDomainService } from '../../../../category/ap-domain/services/ap-domain.service';
import { ConnectionService } from '../../../connection/services/connection.service';
import { ReportGroupService } from '../../../report-group/services/report-group.service';
import {
  buildStatusOptions,
  handleReportCodeTyping,
  normalizeReportCode,
  REPORT_CODE_PATTERN,
  REPORT_STATUS,
} from '../../../shared/constants/report-shared.const';
import { SelectOption } from '../../../shared/dto/report-shared.dto';
import {
  JRXML_FILE_ACCEPT,
  REPORT_CONFIG_MAX_LENGTH,
} from '../../constants/report-management.const';
import { ReportConfigFormDialogData, ReportConfigRequest } from '../../dto/report-config.dto';
import { ReportConfigService } from '../../services/report-config.service';
import { TemplateVariantSectionComponent } from '../template-variant-section/template-variant-section.component';

/** Checkbox của form trả boolean; DB lưu NUMBER(1) 1/0. */
const toFlag = (value: boolean | null | undefined): number => (value ? 1 : 0);
const fromFlag = (value: number | null | undefined): boolean => value === 1;

@Component({
  selector: 'cdtnn-report-designer-dialog',
  standalone: true,
  imports: [
    CmmCheckboxComponent,
    CmmTabComponent,
    CmmTabListComponent,
    CmmTabPanelComponent,
    CmmTabPanelsComponent,
    CmmTabsComponent,
    CmmTextareaDirective,
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
    TemplateVariantSectionComponent,
  ],
  templateUrl: './report-designer-dialog.component.html',
  styleUrl: './report-designer-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportDesignerDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(ReportConfigService);
  private readonly groupService = inject(ReportGroupService);
  private readonly connectionService = inject(ConnectionService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly toastService = inject(ToastService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly injector = inject(Injector);

  private readonly dialogData = this.dialogConfig.data as ReportConfigFormDialogData | undefined;
  readonly mode = this.dialogData?.mode ?? 'add';
  readonly editData = this.dialogData?.editData;
  readonly isEdit = this.mode === 'edit';
  readonly isCopy = this.mode === 'copy';

  readonly maxLength = REPORT_CONFIG_MAX_LENGTH;
  readonly fileAccept = JRXML_FILE_ACCEPT;
  readonly statusOptions = buildStatusOptions((key) => this.translate.instant(key));
  /** Ký hiệu cố định của mẫu mã; ký hiệu khác ({orgCode}, {department}…) tra theo tên cột nguồn Đơn vị. */
  readonly codePatternTokens = '{yyyy} {MM} {dd} {NNN} {org} {orgCode} {department} {p:THAM_SO}';

  /** Dịch mỗi lần vẽ (không dịch lúc khởi tạo — F5 chưa nạp xong từ điển sẽ ra tiếng Anh). */
  get codeSeqScopeOptions(): { label: string; value: string }[] {
    return ['GLOBAL', 'ORG', 'ORG_PERIOD'].map((value) => ({
      label: this.translate.instant(`reportConfig.codeSeqScope.${value}`),
      value,
    }));
  }

  readonly submitting = signal(false);
  readonly activeTab = signal('general');
  readonly groupOptions = signal<SelectOption[]>([]);
  readonly connectionOptions = signal<SelectOption[]>([]);
  /** Cấp đơn vị (AP_DOMAIN `WAREHOUSE_LEVEL`) cho ô Cấp đơn vị thấp nhất. */
  readonly orgLevelOptions = signal<{ label: string; value: string }[]>([]);
  /** Tên file .jrxml vừa tải lên — chỉ để hiển thị, nội dung nằm trong form. */
  readonly templateFileName = signal('');
  @ViewChild(TemplateVariantSectionComponent)
  private templateVariantSection?: TemplateVariantSectionComponent;

  readonly title = this.resolveTitle();

  private resolveTitle(): string {
    if (this.isEdit) {
      return 'reportConfig.form.editTitle';
    }
    return this.isCopy ? 'reportConfig.form.copyTitle' : 'reportConfig.form.addTitle';
  }

  /** Báo cáo cha của tab "Biến thể" — chỉ có khi SỬA (bản mới chưa có id). */
  get variantReportId(): number | null {
    return this.isEdit ? (this.editData?.reportConfigId ?? null) : null;
  }

  readonly form = this.fb.group({
    code: [{ value: '', disabled: this.isEdit }, [Validators.required, Validators.pattern(REPORT_CODE_PATTERN)]],
    name: ['', Validators.required],
    reportGroupId: [null as number | null],
    reportConnectionId: [null as number | null],
    description: [''],
    labelWidth: [''],
    scriptValidate: [''],
    codePattern: [''],
    codeSeqScope: [null as string | null],
    lowestOrgLevel: [null as string | null],
    designTemplate: [''],
    viewExport: [true],
    exportOnline: [true],
    exportOffline: [false],
    exportPdf: [true],
    exportExcel: [false],
    exportXls: [false],
    exportDoc: [false],
    exportCsv: [false],
    apiCallable: [false],
    checkDuplicate: [false],
    dataExportMode: [false],
    status: [REPORT_STATUS.ACTIVE as number, Validators.required],
  });

  ngOnInit(): void {
    this.applyInitialData();
    this.loadDropdowns();
  }

  /** Đọc file .jrxml thành chuỗi và đổ vào form (không upload riêng — đi cùng lệnh lưu). */
  handleTemplateFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) {
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      this.form.controls.designTemplate.setValue(typeof reader.result === 'string' ? reader.result : '');
      this.form.controls.designTemplate.markAsDirty();
      this.templateFileName.set(file.name);
    };
    reader.onerror = () =>
      this.feedback.showLocalError('reportConfig.message.readTemplateFailed');
    reader.readAsText(file, 'UTF-8');
    // Cho phép chọn LẠI cùng một file (input file không bắn change nếu value không đổi).
    input.value = '';
  }

  /** Tải nội dung .jrxml đang có về máy để sửa bằng Jaspersoft Studio. */
  handleDownloadTemplate(): void {
    const content = this.form.controls.designTemplate.value ?? '';
    if (!content) {
      return;
    }
    const blob = new Blob([content], { type: 'application/xml;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `${this.form.getRawValue().code || 'report'}.jrxml`;
    link.click();
    URL.revokeObjectURL(url);
  }

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      const firstInvalidField = this.form.controls.code.invalid
        ? 'rc-code'
        : this.form.controls.name.invalid
          ? 'rc-name'
          : null;
      if (firstInvalidField) {
        this.activeTab.set('general');
        afterNextRender(() => focusElement(this.host.nativeElement.querySelector(`#${firstInvalidField}`)), {
          injector: this.injector,
        });
      }
      return;
    }
    const raw = this.form.getRawValue();
    const payload: ReportConfigRequest = {
      reportConfigId: this.isEdit ? this.editData?.reportConfigId : undefined,
      code: normalizeReportCode(raw.code ?? ''),
      name: raw.name?.trim() ?? '',
      reportGroupId: raw.reportGroupId ?? null,
      reportConnectionId: raw.reportConnectionId ?? null,
      description: raw.description?.trim() || null,
      labelWidth: raw.labelWidth?.trim() || null,
      scriptValidate: raw.scriptValidate?.trim() || null,
      codePattern: raw.codePattern?.trim() || null,
      codeSeqScope: raw.codeSeqScope || null,
      lowestOrgLevel: raw.lowestOrgLevel || null,
      // Chưa có ô nhập nhưng backend gán thẳng từ DTO — không gửi là xoá mất quy trình duyệt đã cấu hình.
      flowableProcessKey: this.isEdit ? (this.editData?.flowableProcessKey ?? null) : null,
      // Rỗng khi SỬA = giữ nguyên .jrxml cũ (backend hiểu quy ước này).
      designTemplate: raw.designTemplate || null,
      viewExport: toFlag(raw.viewExport),
      exportOnline: toFlag(raw.exportOnline),
      exportOffline: toFlag(raw.exportOffline),
      exportPdf: toFlag(raw.exportPdf),
      exportExcel: toFlag(raw.exportExcel),
      exportXls: toFlag(raw.exportXls),
      exportDoc: toFlag(raw.exportDoc),
      exportCsv: toFlag(raw.exportCsv),
      apiCallable: toFlag(raw.apiCallable),
      checkDuplicate: toFlag(raw.checkDuplicate),
      dataExportMode: toFlag(raw.dataExportMode),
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
    if (!(this.form.dirty || this.templateVariantSection?.hasUnsavedChanges())) {
      close();
      return;
    }
    this.feedback.confirmDiscardChanges(close);
  }

  handleCodeInput(event: Event): void {
    handleReportCodeTyping(event, (value) => this.form.controls.code.setValue(value));
  }

  setActiveTab(value: string | number | undefined): void {
    if (typeof value === 'string') {
      this.activeTab.set(value);
    }
  }

  private applyInitialData(): void {
    const data = this.editData;
    if (!data) {
      return;
    }
    this.form.patchValue({
      // Nhân bản thì để trống mã cho người dùng nhập mã mới.
      code: this.isCopy ? '' : data.code,
      name: this.isCopy ? `${data.name} (copy)` : data.name,
      reportGroupId: data.reportGroupId ?? null,
      reportConnectionId: data.reportConnectionId ?? null,
      description: data.description ?? '',
      labelWidth: data.labelWidth ?? '',
      scriptValidate: data.scriptValidate ?? '',
      codePattern: data.codePattern ?? '',
      codeSeqScope: data.codeSeqScope ?? null,
      lowestOrgLevel: data.lowestOrgLevel ?? null,
      designTemplate: data.designTemplate ?? '',
      viewExport: fromFlag(data.viewExport),
      exportOnline: fromFlag(data.exportOnline),
      exportOffline: fromFlag(data.exportOffline),
      exportPdf: fromFlag(data.exportPdf),
      exportExcel: fromFlag(data.exportExcel),
      exportXls: fromFlag(data.exportXls),
      exportDoc: fromFlag(data.exportDoc),
      exportCsv: fromFlag(data.exportCsv),
      apiCallable: fromFlag(data.apiCallable),
      checkDuplicate: fromFlag(data.checkDuplicate),
      dataExportMode: fromFlag(data.dataExportMode),
      status: data.status,
    });
    if (data.designTemplate) {
      this.templateFileName.set(`${data.code}.jrxml`);
    }
  }

  private loadDropdowns(): void {
    this.groupService.getOptions().subscribe({
      next: (rows) =>
        this.groupOptions.set(rows.map((row) => ({ label: `${row.code} - ${row.name}`, value: row.id }))),
    });
    this.connectionService.getOptions().subscribe({
      next: (rows) =>
        this.connectionOptions.set(rows.map((row) => ({ label: `${row.code} - ${row.name}`, value: row.id }))),
    });
    this.apDomainService.getByTypeActive('WAREHOUSE_LEVEL').subscribe({
      next: (rows) => this.orgLevelOptions.set((rows ?? []).map((row) => ({ label: row.name, value: row.code }))),
    });
  }
}
