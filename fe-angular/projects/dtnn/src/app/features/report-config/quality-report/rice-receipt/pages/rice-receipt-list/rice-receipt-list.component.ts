import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  OnInit,
  signal,
  TemplateRef,
  untracked,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmCheckboxComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  ColumnDefinition,
  StatusBadgeDirective,
  StatusType,
} from '@cdtnn-core/ui';
import { RowActionMenuItem, RowActionsComponent } from '@components/row-actions/row-actions.component';
import { HasPermissionDirective } from '@core/directives/has-permission.directive';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DatePickerModule } from 'primeng/datepicker';
import { DialogModule } from 'primeng/dialog';
import { REPORT_PAGE_SIZE_OPTIONS } from '../../../../shared/constants/report-shared.const';
import { SelectOption } from '../../../../shared/dto/report-shared.dto';
import { ReportPdfDialogComponent } from '../../components/report-pdf-dialog/report-pdf-dialog.component';
import {
  APPROVAL_STATUS_META,
  PERIOD_TYPE_YEAR,
  QUALITY_REPORT_ROW_ACTION,
  REPORT_SOURCE,
  RICE_RECEIPT_REPORT_CODE,
  RICE_RECEIPT_REPORT_NAME_KEY,
} from '../../constants/rice-receipt.const';
import { QualityReportRow, ReportCriteria, UnitLevel } from '../../dto/rice-receipt.dto';
import { RiceReceiptFacade } from '../../rice-receipt.facade';
import { RICE_RECEIPT_LIST_COLUMNS } from './rice-receipt-list.const';

/** Khoảng trắng không ngắt dòng dùng để thụt lề tên đơn vị theo cấp trong ô Đơn vị. */
const INDENT = '   ';

/**
 * Màn **Báo cáo chất lượng gạo nhập kho**: bộ lọc, Danh sách báo cáo đã lập, popup Lập báo cáo và khung
 * xem biểu mẫu PDF. Component chỉ giữ form và hiển thị; quy tắc và lời gọi API nằm ở `RiceReceiptFacade`.
 */
@Component({
  selector: 'cdtnn-rice-receipt-list',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmCheckboxComponent,
    CmmButtonComponent,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    HasPermissionDirective,
    RowActionsComponent,
    DatePickerModule,
    DialogModule,
    ReportPdfDialogComponent,
  ],
  templateUrl: './rice-receipt-list.component.html',
  styleUrls: ['../../../../shared/styles/report-list.scss', './rice-receipt-list.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RiceReceiptListComponent implements OnInit {
  readonly facade = inject(RiceReceiptFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('codeColTemplate', { static: true }) codeColTemplate!: TemplateRef<unknown>;
  @ViewChild('orgColTemplate', { static: true }) orgColTemplate!: TemplateRef<unknown>;
  @ViewChild('periodColTemplate', { static: true }) periodColTemplate!: TemplateRef<unknown>;
  @ViewChild('batchColTemplate', { static: true }) batchColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('reasonColTemplate', { static: true }) reasonColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly reportCode = RICE_RECEIPT_REPORT_CODE;
  readonly reportName = this.translate.instant(RICE_RECEIPT_REPORT_NAME_KEY);
  readonly pageSizeOptions = REPORT_PAGE_SIZE_OPTIONS;
  readonly sources = REPORT_SOURCE;

  /** Kỳ báo cáo (chỉ có "Năm") và Trạng thái: nhãn do facade nạp từ Danh mục dùng chung. */
  readonly periodOptions = this.facade.periodOptions;
  readonly statusOptions = this.facade.statusOptions;
  /** Ô Đợt nhập dùng mã/tên đang hiệu lực trong danh mục DOTNHAP; "Tất cả" là ô trống khi tìm kiếm. */
  readonly batchOptions = this.facade.batchOptions;

  readonly filterForm = this.fb.group({
    orgId: [null as number | null],
    orgLevel: [null as UnitLevel | null],
    periodType: [PERIOD_TYPE_YEAR],
    year: [null as Date | null],
    batch: [null as string | null],
    approvalStatus: [null as string | null],
  });

  /** Form của popup Lập báo cáo: không có Đơn vị (luôn là đơn vị của người dùng) và Cấp đơn vị. */
  readonly createForm = this.fb.group({
    periodType: [PERIOD_TYPE_YEAR],
    year: [null as Date | null],
    batch: [null as string | null],
  });
  readonly createDialogVisible = signal(false);

  /** Ô Đơn vị: nhãn `Tên [MÃ]` thụt lề theo cấp. */
  readonly unitOptions = computed<SelectOption[]>(() =>
    this.facade.units().map((unit) => ({ label: `${INDENT.repeat(unit.depth)}${unit.label}`, value: unit.value })),
  );

  /** Đơn vị đang chọn ở bộ lọc — theo dõi để đổi danh sách Cấp đơn vị. */
  private readonly selectedOrgId = signal<number | null>(null);
  private readonly selectedUnit = computed(
    () => this.facade.units().find((unit) => unit.value === this.selectedOrgId()) ?? null,
  );
  /** Ô Cấp đơn vị: từ cấp của Đơn vị đang chọn trở xuống đến Kho (FR-004a). */
  readonly levelOptions = computed<SelectOption<UnitLevel>[]>(() =>
    this.facade.levelsFrom(this.selectedUnit()?.level).map((level) => ({
      label: this.facade.levelLabel(level),
      value: level,
    })),
  );
  /**
   * Có "-- Tất cả --" hay không: không có khi Đơn vị là Kho (FR-004b), và khi đang check Xuất dữ liệu hệ thống / đã ký
   * (BA chung, mục Quy tắc khi check "Xuất dữ liệu hệ thống" / "Xuất dữ liệu đã ký").
   */
  readonly levelClearable = computed(
    () => this.facade.source() === null && this.selectedUnit()?.level !== 'BUILDING',
  );
  /** Cấp đơn vị người dùng đã chọn trước khi check checkbox nguồn; `undefined` = đang không check. */
  private levelBeforeExport: UnitLevel | null | undefined;
  /** Đơn vị đang chọn ở lần đồng bộ trước trong lúc đang check — để biết người dùng vừa đổi Đơn vị. */
  private exportUnitId: number | null = null;
  /** Nút + Lập báo cáo: enable khi đã nạp xong đơn vị; Đơn vị là Kho vẫn bấm được, chỉ hiện thông báo (FR-006a). */
  readonly createEnabled = this.facade.createEnabled;

  columns: ColumnDefinition[][] = [];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());

    // Đơn vị của người dùng nạp bất đồng bộ: có rồi mới điền giá trị mặc định vào hai form.
    // untracked: lúc reset, cmm-select đọc props() (có disabled theo checkbox) trong writeValue; không chặn thì tick
    // checkbox làm effect chạy lại và reset cả form (mất Đợt nhập, mất Cấp đơn vị).
    effect(() => {
      if (this.facade.userUnit()) {
        untracked(() => this.applyDefaults());
      }
    });

    this.filterForm.controls.orgId.valueChanges.pipe(takeUntilDestroyed()).subscribe((orgId) => {
      this.selectedOrgId.set(orgId);
    });

    // Cấp đơn vị đi theo Đơn vị đang chọn và checkbox nguồn: check thì hiện cấp của Đơn vị, bỏ check thì trả lại.
    effect(() => {
      const exporting = this.facade.source() !== null;
      const unit = this.selectedUnit();
      untracked(() => this.syncLevel(exporting, unit?.value ?? null, unit?.level ?? null));
    });
  }

  ngOnInit(): void {
    this.columns = RICE_RECEIPT_LIST_COLUMNS(
      this.codeColTemplate,
      this.orgColTemplate,
      this.periodColTemplate,
      this.batchColTemplate,
      this.statusColTemplate,
      this.reasonColTemplate,
      this.actionColTemplate,
    );
    this.facade.init();
  }

  // ---------------------------------------------------------------- bộ lọc

  handleSearch(): void {
    if (this.facade.searchEnabled()) {
      this.facade.search(this.filterCriteria());
    }
  }

  /** Nút Làm mới: đưa mọi trường về mặc định, bỏ check hai checkbox và tải lại toàn bộ danh sách (FR-010). */
  handleReset(): void {
    this.facade.clearSource();
    this.applyDefaults();
    this.facade.loadAll();
  }

  handleSourceChange(kind: 'SYSTEM' | 'SIGNED', checked: boolean): void {
    this.facade.toggleSource(kind, checked);
  }

  handleViewReport(): void {
    this.facade.viewReport(this.filterCriteria());
  }

  handleExportExcel(): void {
    this.facade.exportExcel(this.filterCriteria());
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  // ---------------------------------------------------------------- lập báo cáo

  /** Nút + Lập báo cáo: mở popup với giá trị mặc định (AC-037); Đơn vị là Kho thì chỉ báo không được lập (FR-006a). */
  handleOpenCreate(): void {
    if (!this.createEnabled()) {
      return;
    }
    if (this.selectedUnit()?.level === 'BUILDING') {
      this.facade.notifyBuildingCannotCreate();
      return;
    }
    const defaults = this.facade.defaultCriteria();
    this.createForm.reset({
      periodType: PERIOD_TYPE_YEAR,
      year: this.yearToDate(defaults.year),
      batch: defaults.batch,
    });
    this.createDialogVisible.set(true);
  }

  /** Nút Lập báo cáo trong popup; mở được màn hình lập thì đóng popup. */
  handleStartCreate(): void {
    this.facade.startCreate(this.createCriteria(), () => this.createDialogVisible.set(false));
  }

  /** Nút Xuất excel trong popup: tải biểu mẫu theo điều kiện đang nhập, popup vẫn mở (FR-050). */
  handleExportCreateExcel(): void {
    this.facade.exportCreateExcel(this.createCriteria());
  }

  /** Nút Hủy của popup: đóng, không lưu gì (FR-063). */
  handleCancelCreate(): void {
    this.createDialogVisible.set(false);
  }

  // ---------------------------------------------------------------- danh sách

  handleOpenDetail(row: QualityReportRow): void {
    this.facade.openDetail(row);
  }

  /**
   * Thao tác của một dòng: luôn có Xem chi tiết; các thao tác khác theo cờ backend trả về — Xóa (Dự thảo của chính
   * người dùng), Gửi duyệt, Phê duyệt / Từ chối (đúng bước), Hủy (bản Đã duyệt của đơn vị cấp dưới trực tiếp).
   */
  rowMenuItems(row: QualityReportRow): RowActionMenuItem[] {
    const items: RowActionMenuItem[] = [
      { labelKey: 'qualityReport.action.viewDetail', icon: 'pi pi-eye', action: QUALITY_REPORT_ROW_ACTION.VIEW_DETAIL },
    ];
    if (row.canDelete) {
      items.push({
        labelKey: 'qualityReport.action.delete',
        icon: 'pi pi-trash',
        action: QUALITY_REPORT_ROW_ACTION.DELETE,
      });
    }
    if (row.canSubmit) {
      items.push({ labelKey: 'qualityReport.action.submit', icon: 'pi pi-send', action: QUALITY_REPORT_ROW_ACTION.SUBMIT });
    }
    if (row.canApprove) {
      items.push({ labelKey: 'qualityReport.action.approve', icon: 'pi pi-check', action: QUALITY_REPORT_ROW_ACTION.APPROVE });
    }
    if (row.canReject) {
      items.push({ labelKey: 'qualityReport.action.reject', icon: 'pi pi-ban', action: QUALITY_REPORT_ROW_ACTION.REJECT });
    }
    if (row.canCancel) {
      items.push({ labelKey: 'qualityReport.action.cancel', icon: 'pi pi-times-circle', action: QUALITY_REPORT_ROW_ACTION.CANCEL });
    }
    return items;
  }

  /** Chuyển thao tác đã chọn ở cột Hành động sang facade; facade kiểm tra lại cờ trước khi gọi API. */
  handleRowAction(action: string, row: QualityReportRow): void {
    if (action === QUALITY_REPORT_ROW_ACTION.VIEW_DETAIL) {
      this.facade.openDetail(row);
    } else if (action === QUALITY_REPORT_ROW_ACTION.DELETE) {
      this.facade.deleteDraft(row);
    } else if (action === QUALITY_REPORT_ROW_ACTION.SUBMIT) {
      this.facade.submitReport(row);
    } else if (action === QUALITY_REPORT_ROW_ACTION.APPROVE) {
      this.facade.approveReport(row);
    } else if (action === QUALITY_REPORT_ROW_ACTION.REJECT) {
      this.facade.rejectReport(row);
    } else if (action === QUALITY_REPORT_ROW_ACTION.CANCEL) {
      this.facade.cancelReport(row);
    }
  }

  /** Cột Đơn vị: mã + tên đơn vị lập. */
  orgLabel(row: QualityReportRow): string {
    return [row.orgCode, row.orgName].filter(Boolean).join(' - ');
  }

  statusBadge(status: string): StatusType {
    return APPROVAL_STATUS_META[status]?.badge ?? 'disabled';
  }

  statusLabel(status: string): string {
    return this.facade.statusLabel(status);
  }

  // ---------------------------------------------------------------- nội bộ

  /** Đưa bộ lọc về mặc định: đơn vị của người dùng, mọi cấp, năm hiện tại − 1, Đợt nhập Tất cả. */
  private applyDefaults(): void {
    // Làm mới bỏ check checkbox: không trả lại cấp đã chọn trước khi check, mà về "Tất cả".
    this.levelBeforeExport = undefined;
    this.exportUnitId = null;
    const defaults = this.facade.defaultCriteria();
    this.filterForm.reset({
      orgId: defaults.orgId,
      orgLevel: null,
      periodType: PERIOD_TYPE_YEAR,
      year: this.yearToDate(defaults.year),
      batch: defaults.batch,
      approvalStatus: null,
    });
  }

  /**
   * Đang check Xuất dữ liệu hệ thống / đã ký: Cấp đơn vị = cấp của Đơn vị đang chọn, không có Tất cả (BA chung); ô vẫn
   * bị khóa vì biểu mẫu luôn đến Ngăn/lô (BA riêng CLGNK). Bỏ check: trả lại cấp người dùng chọn trước đó.
   */
  private syncLevel(exporting: boolean, unitId: number | null, unitLevel: UnitLevel | null): void {
    const control = this.filterForm.controls.orgLevel;
    if (exporting) {
      const justChecked = this.levelBeforeExport === undefined;
      if (justChecked) {
        this.levelBeforeExport = control.value;
      }
      const unitChanged = !justChecked && unitId !== this.exportUnitId;
      this.exportUnitId = unitId;
      // Vừa check: giữ cấp đang chọn (BA riêng "giữ nguyên giá trị"); Tất cả hoặc đổi Đơn vị thì về cấp của Đơn vị.
      const current = control.value;
      if (unitChanged || !current || !this.facade.levelsFrom(unitLevel).includes(current)) {
        control.setValue(unitLevel);
      }
      return;
    }
    if (this.levelBeforeExport !== undefined) {
      control.setValue(this.levelBeforeExport);
      this.levelBeforeExport = undefined;
      this.exportUnitId = null;
    }
    this.syncLevelWithUnit();
  }

  /** Đổi Đơn vị thì Cấp đơn vị đang chọn có thể không còn hợp lệ: bỏ chọn; đơn vị cấp Kho thì chọn sẵn "Kho". */
  private syncLevelWithUnit(): void {
    const control = this.filterForm.controls.orgLevel;
    const allowed = this.facade.levelsFrom(this.selectedUnit()?.level);
    if (this.selectedUnit()?.level === 'BUILDING') {
      control.setValue('BUILDING');
    } else if (control.value && !allowed.includes(control.value)) {
      control.setValue(null);
    }
  }

  private filterCriteria(): ReportCriteria {
    const value = this.filterForm.getRawValue();
    return {
      orgId: value.orgId,
      orgLevel: value.orgLevel,
      year: value.periodType ? (value.year?.getFullYear() ?? null) : null,
      batch: value.batch,
      approvalStatus: value.approvalStatus,
    };
  }

  private createCriteria(): ReportCriteria {
    const value = this.createForm.getRawValue();
    return {
      orgId: this.facade.userUnit()?.value ?? null,
      orgLevel: null,
      year: value.periodType ? (value.year?.getFullYear() ?? null) : null,
      batch: value.batch,
      approvalStatus: null,
    };
  }

  /** Ô Thời gian là lịch chọn năm nên giá trị của control là `Date` (ngày 01/01 của năm đó). */
  private yearToDate(year: number | null): Date | null {
    return year ? new Date(year, 0, 1) : null;
  }
}
