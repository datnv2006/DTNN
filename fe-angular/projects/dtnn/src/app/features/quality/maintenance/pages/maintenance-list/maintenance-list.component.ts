import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  type OnInit,
  type TemplateRef,
  ViewChild,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTabComponent,
  CmmTabListComponent,
  CmmTabsComponent,
  CmmTextDirective,
  StatusBadgeDirective,
  type CDTNNPaginatorState,
  type ColumnDefinition,
  type StatusType,
} from '@cdtnn-core/ui';
import { type BulkAction, BulkActionBarComponent } from '@components/bulk-action-bar/bulk-action-bar.component';
import { RowActionsComponent, type RowActionMenuItem } from '@components/row-actions/row-actions.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate, toApiDate } from '@utils/format-date';
import { approvalBadgeStatus, getApprovalStatusLabel } from '../../../shared/constants/quality-common.const';
import type { QualityDialogMode, QualityOption } from '../../../shared/dto/quality-common.dto';
import { QualityOptionService, type WarehouseTreeNode } from '../../../shared/services/quality-option.service';
import { MaintenanceFormDialogComponent } from '../../components/maintenance-form-dialog/maintenance-form-dialog.component';
import { WarrantyLookupComponent } from '../../components/warranty-lookup/warranty-lookup.component';
import {
  SERIAL_TYPE,
  SERIAL_TYPE_FALLBACK_OPTIONS,
  pickSerialTypeOptions,
  serialNoLabelKey,
  serialTypeLabel,
} from '../../constants/maintenance-serial.util';
import {
  MAINTENANCE_APPROVAL_STATUS_OPTIONS,
  MAINTENANCE_MAX_LENGTH,
  MAINTENANCE_PAGE_SIZE_OPTIONS,
  MAINTENANCE_TABS,
  MAINTENANCE_WARRANTY_STATE_OPTIONS,
  WARRANTY_NEAR_EXPIRY_DAYS,
  canDeleteMaintenance,
  canEditMaintenance,
  getMaintenanceOperationTypeLabel,
  getWarrantyStateLabel,
  getWarrantyTypeLabel,
  maintenanceScheduleStatus,
  warrantyCoverageBadge,
  warrantyCoverageLabel,
  warrantyCoveragePanelBadge,
  warrantyCoveragePanelLabel,
  warrantyGoodsTitle,
  warrantyDaysLeft,
  warrantyStateBadge,
} from '../../constants/maintenance.const';
import type {
  MaintenanceFormDialogData,
  MaintenanceRecord,
  MaintenanceSavedResult,
  MaintenanceTabKey,
} from '../../dto/maintenance.dto';
import { MaintenanceFacade } from '../../maintenance.facade';
import { MAINTENANCE_LIST_COLUMNS, MAINTENANCE_SERVICE_LOG_COLUMNS } from './maintenance-list.const';

/**
 * Màn **Quản lý bảo hành bảo dưỡng** — 3 tab: Bảo hành · Bảo dưỡng · Tra cứu thông tin BH.
 *
 * Bộ cột đổi theo tab (xem `MAINTENANCE_LIST_COLUMNS`) nên `columns` dựng lại mỗi lần đổi tab chứ
 * không khai cố định trong `ngOnInit`.
 */
@Component({
  selector: 'dtnn-maintenance-list',
  standalone: true,
  imports: [
    CommonModule,
    CmmSearchInputComponent,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmTabsComponent,
    CmmTabListComponent,
    CmmTabComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
    BulkActionBarComponent,
    MaintenanceFormDialogComponent,
    WarrantyLookupComponent,
  ],
  templateUrl: './maintenance-list.component.html',
  styleUrl: './maintenance-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MaintenanceListComponent implements OnInit {
  readonly facade = inject(MaintenanceFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private readonly optionService = inject(QualityOptionService);

  @ViewChild('linkColTemplate', { static: true }) linkColTemplate!: TemplateRef<unknown>;
  @ViewChild('textColTemplate', { static: true }) textColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('warrantyStateColTemplate', { static: true }) warrantyStateColTemplate!: TemplateRef<unknown>;
  @ViewChild('daysLeftColTemplate', { static: true }) daysLeftColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;
  @ViewChild('logDateColTemplate', { static: true }) logDateColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionHeaderTemplate', { static: true }) actionHeaderTemplate!: TemplateRef<unknown>;
  @ViewChild('rowNoColTemplate', { static: true }) rowNoColTemplate!: TemplateRef<unknown>;
  @ViewChild('goodsLinkColTemplate', { static: true }) goodsLinkColTemplate!: TemplateRef<unknown>;
  @ViewChild('coverageColTemplate', { static: true }) coverageColTemplate!: TemplateRef<unknown>;
  @ViewChild('trailingActionColTemplate', { static: true }) trailingActionColTemplate!: TemplateRef<unknown>;
  @ViewChild('cycleColTemplate', { static: true }) cycleColTemplate!: TemplateRef<unknown>;

  readonly tabs = MAINTENANCE_TABS;
  readonly pageSizeOptions = MAINTENANCE_PAGE_SIZE_OPTIONS;
  readonly maxLength = MAINTENANCE_MAX_LENGTH;
  readonly warrantyStateOptions = MAINTENANCE_WARRANTY_STATE_OPTIONS;
  readonly approvalStatusOptions = MAINTENANCE_APPROVAL_STATUS_OPTIONS;

  readonly goodsCategoryOptions = signal<QualityOption<number>[]>([]);
  readonly siteOptions = signal<QualityOption<number>[]>([]);
  /** Danh mục `SERIAL_TYPE` cho panel THÔNG TIN BẢO HÀNH ("Kiểu quản lý serial" hiện TÊN); lỗi/rỗng → dự phòng nhúng. */
  readonly serialTypeOptions = signal<QualityOption<string>[]>(SERIAL_TYPE_FALLBACK_OPTIONS);
  readonly serialType = SERIAL_TYPE;
  /** Cột bảng bộ phận của panel: STT · Tên bộ phận · Số serial bộ phận (`index` bắt buộc để `cdtnn-table` vẽ ô thân bảng). */
  readonly partColumns: ColumnDefinition[][] = [
    [
      { header: 'common.order', field: 'rowNo', width: '64px', index: 1, tdClassName: 'text-center', thClassName: 'text-center' },
      { header: 'qualityMaintenance.field.partName', field: 'partName', index: 2 },
      { header: 'qualityMaintenance.field.partSerialNo', field: 'partSerialNo', index: 3 },
    ],
  ];
  readonly advancedFilterVisible = signal(false);

  columns: ColumnDefinition[][] = [];
  serviceLogColumns: ColumnDefinition[][] = [];
  /** Bảng "3. LỊCH SỬ BẢO HÀNH" của panel: đúng 4 cột prototype (không STT, không Ghi chú). */
  warrantyLogColumns: ColumnDefinition[][] = [];
  selectedRows: MaintenanceRecord[] = [];

  /** Menu ⋮ của prototype (`renderRowActions`): Xem chi tiết luôn có; Cập nhật · Xóa chỉ khi Dự thảo. */
  private readonly draftRowMenu: RowActionMenuItem[] = [
    { labelKey: 'qualityMaintenance.action.viewDetail', icon: 'pi pi-eye', action: 'view' },
    { labelKey: 'qualityMaintenance.action.update', icon: 'pi pi-pencil', action: 'edit' },
    { labelKey: 'common.delete', icon: 'pi pi-trash', action: 'delete' },
  ];
  private readonly viewOnlyRowMenu: RowActionMenuItem[] = [this.draftRowMenu[0]];
  /** Tab Bảo hành: menu ⋮ chỉ còn "Tải xuống" — Xem/Cập nhật/Xóa là icon ngay trên dòng (đặc tả 30/09). */
  readonly warrantyRowMenu: RowActionMenuItem[] = [
    { labelKey: 'qualityMaintenance.action.download', icon: 'pi pi-download', action: 'download' },
  ];

  readonly bulkActions: BulkAction[] = [
    { labelKey: 'common.delete', key: 'delete', icon: 'pi pi-trash', severity: 'danger', outlined: true },
  ];

  readonly quickForm = this.fb.group({ keyword: [''] });

  readonly filterForm = this.fb.group({
    approvalStatus: [null as string | null],
    siteId: [null as number | null],
    warrantyState: [null as string | null],
    goodsCategoryId: [null as number | null],
    fromDate: [null as Date | null],
    toDate: [null as Date | null],
  });

  readonly isWarrantyTab = computed(() => this.facade.activeTab() === 'bao-hanh');
  readonly isMaintenanceTab = computed(() => this.facade.activeTab() === 'bao-duong');

  /** Tô nền dòng đang hiện ở panel thông tin (Bảo hành hoặc Bảo dưỡng) — kể cả dòng đầu được chọn sẵn khi tải trang. */
  readonly highlightSelected = (row: MaintenanceRecord): boolean =>
    (this.isWarrantyTab() || this.isMaintenanceTab()) && row?.id != null && row.id === this.facade.selectedRow()?.id;

  /** Panel lịch sử bảo hành chỉ hiện khi đã chọn một thiết bị. */
  readonly logsPanelVisible = computed(() => !!this.facade.selectedRow());
  /** Tab Tra cứu là read-only — ẩn toolbar Thêm mới, thanh chọn nhiều dòng và cột Thao tác. */
  readonly readOnly = computed(() => this.facade.tabConfig().readOnly);

  /**
   * Dòng không ở Dự thảo thì checkbox bị khóa (prototype `renderTable`: `disabled` khi không sửa được).
   * `cdtnn-table` đọc cờ `disabled` trên chính dòng dữ liệu.
   */
  readonly tableRows = computed<(MaintenanceRecord & { disabled?: boolean })[]>(() =>
    this.facade.list().map((row) => (canDeleteMaintenance(row.approvalStatus) ? row : { ...row, disabled: true })),
  );

  /**
   * Dữ liệu truyền xuống TRANG form — `computed` để giữ nguyên tham chiếu giữa các lượt render:
   * trả object mới mỗi lần thì `ngOnChanges` của form chạy liên tục và form bị nạp lại vô hạn.
   */
  readonly formData = computed<MaintenanceFormDialogData>(() => {
    const viewMode = this.facade.viewMode();
    let mode: QualityDialogMode = 'view';
    if (viewMode === 'create') {
      mode = 'add';
    } else if (viewMode === 'update') {
      mode = 'edit';
    }
    return {
      mode,
      tab: (this.facade.activeTab() ?? 'bao-hanh') as MaintenanceTabKey,
      editData: this.facade.editingRow() ?? undefined,
    };
  });

  get allPlaceHolder(): string {
    return this.translate.instant('common.all');
  }

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
    // Bỏ tick theo store: facade chỉ xóa `selectedIds` khi xóa hàng loạt xong — bấm Hủy thì giữ nguyên.
    effect(() => {
      if (!this.facade.selectedIds().length) {
        this.selectedRows = [];
      }
    });
  }

  ngOnInit(): void {
    this.serviceLogColumns = MAINTENANCE_SERVICE_LOG_COLUMNS(this.logDateColTemplate);
    this.warrantyLogColumns = this.serviceLogColumns.map((row) => row.slice(0, 4));
    this.facade.init();
    this.rebuildColumns();
    this.loadFilterOptions();
  }

  private rebuildColumns(): void {
    this.columns = MAINTENANCE_LIST_COLUMNS(
      {
        link: this.linkColTemplate,
        text: this.textColTemplate,
        date: this.dateColTemplate,
        warrantyState: this.warrantyStateColTemplate,
        daysLeft: this.daysLeftColTemplate,
        status: this.statusColTemplate,
        action: this.actionColTemplate,
        actionHeader: this.actionHeaderTemplate,
        rowNo: this.rowNoColTemplate,
        goodsLink: this.goodsLinkColTemplate,
        coverage: this.coverageColTemplate,
        trailingAction: this.trailingActionColTemplate,
        cycle: this.cycleColTemplate,
      },
      (this.facade.activeTab() as MaintenanceTabKey) ?? 'bao-hanh',
    );
  }

  private loadFilterOptions(): void {
    this.optionService
      .domainOptions('SERIAL_TYPE', SERIAL_TYPE_FALLBACK_OPTIONS)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (options) => this.serialTypeOptions.set(pickSerialTypeOptions(options)),
        error: () => this.serialTypeOptions.set(SERIAL_TYPE_FALLBACK_OPTIONS),
      });
    this.optionService
      .goodsCategories()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (options) => this.goodsCategoryOptions.set(options),
        error: () => this.goodsCategoryOptions.set([]),
      });
    this.optionService
      .warehouseTree()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (roots) => this.siteOptions.set(this.collectSites(roots)),
        error: () => this.siteOptions.set([]),
      });
  }

  /** Điểm kho = mọi node cấp SITE của cây kho. */
  private collectSites(roots: WarehouseTreeNode[]): QualityOption<number>[] {
    const sites: QualityOption<number>[] = [];
    const walk = (node: WarehouseTreeNode): void => {
      if (node.whLevel === 'SITE') {
        sites.push({ value: node.id, label: node.name });
      }
      (node.children ?? []).forEach(walk);
    };
    roots.forEach(walk);
    return sites;
  }

  /** `cmm-tabs` trả giá trị dạng `string | number`; chỉ nhận đúng khóa tab đã khai. */
  handleTabValue(value: string | number | undefined): void {
    const tab = this.tabs.find((item) => item.key === value);
    if (tab && tab.key !== this.facade.activeTab()) {
      this.handleTabChange(tab.key);
    }
  }

  handleTabChange(tab: MaintenanceTabKey): void {
    this.selectedRows = [];
    this.facade.changeTab(tab);
    this.rebuildColumns();
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  handleSearch(): void {
    const filter = this.filterForm.getRawValue();
    this.facade.search({
      ...this.quickForm.getRawValue(),
      approvalStatus: filter.approvalStatus,
      siteId: filter.siteId,
      warrantyState: filter.warrantyState,
      goodsCategoryId: filter.goodsCategoryId,
      // Khoảng ngày áp vào trường nào là do tab quyết định — backend đọc theo `serviceType`.
      fromDate: toApiDate(filter.fromDate),
      toDate: toApiDate(filter.toDate),
    });
  }

  /**
   * Nút "Tìm kiếm" trong khối lọc nâng cao — **giữ khối mở** sau khi tìm.
   *
   * ⚠ Cố ý LỆCH prototype: `btnAdvSearch` bên đó gọi `onSearch()` rồi `setAdvOpen(false)`
   * (`shared/list-page-common.js` §`initAdvFilterAndTabs`). Thu khối lại làm người dùng không
   * còn thấy điều kiện vừa nhập trong khi lưới đã lọc theo chúng — phải bấm mở lại mới biết
   * đang lọc gì. hanx báo là lỗi 14/09; muốn thu thì bấm "Ẩn lọc nâng cao".
   */
  handleAdvancedSearch(): void {
    this.handleSearch();
  }

  handleReset(): void {
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({
      approvalStatus: null,
      siteId: null,
      warrantyState: null,
      goodsCategoryId: null,
      fromDate: null,
      toDate: null,
    });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.selectedRows = [];
    this.facade.changePage(event);
  }

  handleSelectionChange(rows: MaintenanceRecord[]): void {
    this.selectedRows = rows ?? [];
    this.facade.setSelectedRows(this.selectedRows);
  }

  handleClearSelection(): void {
    this.selectedRows = [];
    this.facade.clearSelection();
  }

  handleBulkAction(key: string): void {
    if (key === 'delete') {
      this.facade.confirmBulkDelete();
    }
  }

  rowNumber(row: MaintenanceRecord): number {
    return this.tableRows().indexOf(row) + 1 + this.facade.currentPage() * this.facade.pageSize();
  }

  rowMenu(row: MaintenanceRecord): RowActionMenuItem[] {
    return canEditMaintenance(row.approvalStatus) ? this.draftRowMenu : this.viewOnlyRowMenu;
  }

  handleRowMenu(action: string, row: MaintenanceRecord): void {
    if (action === 'view') {
      this.handleView(row);
    } else if (action === 'edit') {
      this.handleEdit(row);
    } else if (action === 'delete') {
      this.handleDelete(row);
    } else if (action === 'download') {
      this.facade.downloadRow(row);
    }
  }

  /** Bấm dòng (trừ checkbox / link / nút thao tác) → panel hiện dòng đó (Bảo hành hoặc Bảo dưỡng). */
  handleRowClick(row: Record<string, unknown>): void {
    const record = row as unknown as MaintenanceRecord;
    if ((this.isWarrantyTab() || this.isMaintenanceTab()) && record?.id != null) {
      this.facade.selectWarrantyRow(record);
    }
  }

  scheduleStatus(date?: string | null): { labelKey: string; status: StatusType } {
    return maintenanceScheduleStatus(date);
  }

  maintenanceTypeLabel(value?: string | null): string {
    return getMaintenanceOperationTypeLabel(value);
  }

  warehousePath(row: MaintenanceRecord): string {
    return [row.siteName, row.warehouseName, row.binName].filter((x) => x && x !== '-').join(' › ') || '-';
  }

  goodsTitle(row: MaintenanceRecord): string {
    return warrantyGoodsTitle(row);
  }

  /** Panel: Tên Kiểu quản lý serial của hồ sơ (hồ sơ cũ chưa có kiểu → "-" ở template). */
  serialTypeName(row: MaintenanceRecord): string {
    return serialTypeLabel(this.serialTypeOptions(), row.serialType);
  }

  /** Panel: nhãn ô serial theo kiểu — "Số serial lô" (kiểu 1) / "Số serial tổng" (kiểu 2, 3) / "Số serial". */
  serialNoLabel(row: MaintenanceRecord): string {
    return serialNoLabelKey(row.serialType);
  }

  /** Bảng bộ phận của panel — dòng đã lưu, STT theo thứ tự hiển thị. */
  panelParts(row: MaintenanceRecord): { rowNo: number; partName: string; partSerialNo: string }[] {
    return (row.parts ?? []).map((part, index) => ({
      rowNo: index + 1,
      partName: part.partName ?? '',
      partSerialNo: part.partSerialNo ?? '',
    }));
  }

  coverageLabel(value?: string | null): string {
    return warrantyCoverageLabel(value);
  }

  coverageBadge(value?: string | null): StatusType {
    return warrantyCoverageBadge(value);
  }

  coveragePanelLabel(value?: string | null): string {
    return warrantyCoveragePanelLabel(value);
  }

  coveragePanelBadge(value?: string | null): StatusType {
    return warrantyCoveragePanelBadge(value);
  }

  warrantyTypeLabel(value?: string | null): string {
    return getWarrantyTypeLabel(value);
  }

  handleExport(): void {
    this.facade.exportList();
  }

  handleAdd(): void {
    this.facade.openCreate();
  }

  handleView(row: MaintenanceRecord): void {
    this.facade.openView(row);
  }

  handleEdit(row: MaintenanceRecord): void {
    this.facade.openUpdate(row);
  }

  handleDelete(row: MaintenanceRecord): void {
    this.facade.confirmDelete(row);
  }

  handleOpenLogs(row: MaintenanceRecord): void {
    this.facade.openServiceLogs(row);
  }

  handleCloseLogs(): void {
    this.facade.closeServiceLogs();
  }

  handleFormSaved(result: MaintenanceSavedResult): void {
    this.facade.handleFormSaved(result);
  }

  displayDate(value?: string | null): string {
    return formatDate(value, false);
  }

  displayWarrantyState(value?: string | null): string {
    return getWarrantyStateLabel(value);
  }

  warrantyBadge(value?: string | null): StatusType {
    return warrantyStateBadge(value);
  }

  approvalLabel(value?: string | null): string {
    return getApprovalStatusLabel(value);
  }

  approvalBadge(value?: string | null): StatusType {
    return approvalBadgeStatus(value);
  }

  /** Số ngày còn lại; `null` (chưa có ngày hết hạn) hiện dấu gạch thay vì số 0. */
  daysLeft(value?: string | null): number | null {
    return warrantyDaysLeft(value);
  }

  /** Quá hạn tô đỏ, sắp hết hạn tô cam — cùng cách prototype đánh dấu cột này. */
  daysLeftClass(value?: string | null): string {
    const days = warrantyDaysLeft(value);
    if (days == null) {
      return '';
    }
    if (days < 0) {
      return 'maintenance-list__days--expired';
    }
    return days <= WARRANTY_NEAR_EXPIRY_DAYS ? 'maintenance-list__days--warning' : '';
  }

  canEdit(row: MaintenanceRecord): boolean {
    return canEditMaintenance(row.approvalStatus);
  }

  canDelete(row: MaintenanceRecord): boolean {
    return canDeleteMaintenance(row.approvalStatus);
  }
}
