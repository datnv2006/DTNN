import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  type OnInit,
  type TemplateRef,
  ViewChild,
  computed,
  inject,
  linkedSignal,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  type CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmSelectbuttonComponent,
  CmmTextDirective,
  CommonDialogService,
  type ColumnDefinition,
  StatusBadgeDirective,
  type StatusType,
  ToastService,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate, toApiDate } from '@utils/format-date';
import { saveAs } from 'file-saver';
import moment from 'moment';
import type { QualityOption } from '../../../shared/dto/quality-common.dto';
import { QualityOptionService, type WarehouseTreeNode } from '../../../shared/services/quality-option.service';
import { keepSelectButtonValue } from '../../../shared/utils/select-button.util';
import {
  MAINTENANCE_PAGE_SIZE_OPTIONS,
  MAINTENANCE_WARRANTY_STATE,
  getWarrantyStateLabel,
  warrantyDaysLeft,
  warrantyStateBadge,
} from '../../constants/maintenance.const';
import type {
  MaintenanceRecord,
  MaintenanceSearchCriteria,
  MaintenanceSearchParams,
  WarrantyLookupStatistics,
} from '../../dto/maintenance.dto';
import { MaintenanceService } from '../../services/maintenance.service';
import { WarrantyDetailDialogComponent } from '../warranty-detail-dialog/warranty-detail-dialog.component';

interface StatusTabItem {
  key: string;
  labelKey: string;
  value: string | null;
}

@Component({
  selector: 'dtnn-warranty-lookup',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmSelectbuttonComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
  ],
  templateUrl: './warranty-lookup.component.html',
  styleUrl: './warranty-lookup.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class WarrantyLookupComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(MaintenanceService);
  private readonly optionService = inject(QualityOptionService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  @ViewChild('rowNoColTemplate', { static: true }) rowNoColTemplate!: TemplateRef<unknown>;
  @ViewChild('goodsNameColTemplate', { static: true }) goodsNameColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('warrantyMonthsColTemplate', { static: true }) warrantyMonthsColTemplate!: TemplateRef<unknown>;
  @ViewChild('daysLeftColTemplate', { static: true }) daysLeftColTemplate!: TemplateRef<unknown>;
  @ViewChild('serviceCountColTemplate', { static: true }) serviceCountColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = MAINTENANCE_PAGE_SIZE_OPTIONS;

  // Options
  readonly equipmentTypeOptions = signal<QualityOption<number>[]>([]);
  readonly siteOptions = signal<QualityOption<number>[]>([]);
  readonly buildingOptions = signal<QualityOption<number>[]>([]);
  readonly binOptions = signal<QualityOption<number>[]>([]);
  readonly supplierOptions = signal<QualityOption<string>[]>([]);

  readonly warrantyStateFilterOptions = computed<QualityOption<string>[]>(() => [
    { value: MAINTENANCE_WARRANTY_STATE.NOT_STARTED, label: this.translate.instant('qualityMaintenance.warrantyLookup.warrantyStateText.notStarted') },
    { value: MAINTENANCE_WARRANTY_STATE.ACTIVE, label: this.translate.instant('qualityMaintenance.warrantyLookup.warrantyStateText.active') },
    { value: MAINTENANCE_WARRANTY_STATE.NEAR_EXPIRY, label: this.translate.instant('qualityMaintenance.warrantyLookup.warrantyStateText.nearExpiry') },
    { value: MAINTENANCE_WARRANTY_STATE.EXPIRED, label: this.translate.instant('qualityMaintenance.warrantyLookup.warrantyStateText.expired') },
  ]);

  readonly warrantyTypeFilterOptions = computed<QualityOption<string>[]>(() => [
    { value: 'PERIODIC', label: this.translate.instant('qualityMaintenance.warrantyLookup.warrantyTypeText.periodic') },
    { value: 'INCIDENT', label: this.translate.instant('qualityMaintenance.warrantyLookup.warrantyTypeText.incident') },
    { value: 'REPAIR', label: this.translate.instant('qualityMaintenance.warrantyLookup.warrantyTypeText.repair') },
  ]);

  // Bộ 5 tab trạng thái
  readonly statusTabs: StatusTabItem[] = [
    { key: 'all', labelKey: 'qualityMaintenance.warrantyLookup.statusTabs.all', value: null },
    { key: MAINTENANCE_WARRANTY_STATE.ACTIVE, labelKey: 'qualityMaintenance.warrantyLookup.statusTabs.active', value: MAINTENANCE_WARRANTY_STATE.ACTIVE },
    { key: MAINTENANCE_WARRANTY_STATE.NOT_STARTED, labelKey: 'qualityMaintenance.warrantyLookup.statusTabs.notStarted', value: MAINTENANCE_WARRANTY_STATE.NOT_STARTED },
    { key: MAINTENANCE_WARRANTY_STATE.NEAR_EXPIRY, labelKey: 'qualityMaintenance.warrantyLookup.statusTabs.nearExpiry', value: MAINTENANCE_WARRANTY_STATE.NEAR_EXPIRY },
    { key: MAINTENANCE_WARRANTY_STATE.EXPIRED, labelKey: 'qualityMaintenance.warrantyLookup.statusTabs.expired', value: MAINTENANCE_WARRANTY_STATE.EXPIRED },
  ];

  readonly activeStatusTab = signal<string>('all');
  readonly statusTabPick = linkedSignal(() => this.activeStatusTab());

  // Thống kê 5 chỉ số KPI (toàn cục)
  readonly statistics = signal<WarrantyLookupStatistics>({
    totalEquipment: 0,
    activeWarranty: 0,
    notStartedWarranty: 0,
    nearExpiryWarranty: 0,
    expiredWarranty: 0,
  });

  // Số lượng hồ sơ đếm theo từng tab trên tập dữ liệu đã lọc (đặc tả yêu cầu badge đếm trên tập lọc)
  readonly tabCounts = signal<WarrantyLookupStatistics>({
    totalEquipment: 0,
    activeWarranty: 0,
    notStartedWarranty: 0,
    nearExpiryWarranty: 0,
    expiredWarranty: 0,
  });

  // Trạng thái bảng
  readonly loading = signal<boolean>(false);
  readonly exporting = signal<boolean>(false);
  readonly rows = signal<MaintenanceRecord[]>([]);
  readonly totalRecords = signal<number>(0);
  readonly page = signal<number>(0);
  readonly pageSize = signal<number>(10);

  columns: ColumnDefinition[][] = [];

  // Form lọc điều kiện tra cứu
  readonly filterForm = this.fb.group({
    equipmentCode: [''],
    equipmentName: [''],
    equipmentTypeId: [null as number | null],
    siteId: [null as number | null],
    partnerOrg: [null as string | null],
    serialNo: [''],
    warrantyState: [null as string | null],
    warrantyType: [null as string | null],
    buildingId: [null as number | null],
    warehouseId: [null as number | null],
    importDateFrom: [null as Date | null],
    importDateTo: [null as Date | null],
    warrantyStartDateFrom: [null as Date | null],
    warrantyStartDateTo: [null as Date | null],
    warrantyEndDateFrom: [null as Date | null],
    warrantyEndDateTo: [null as Date | null],
  });

  private warehouseNodes = new Map<number, WarehouseTreeNode>();
  private allBuildings: QualityOption<number>[] = [];
  private allBins: QualityOption<number>[] = [];

  get allPlaceholder(): string {
    return this.translate.instant('qualityMaintenance.warrantyLookup.filter.placeholder.all');
  }

  ngOnInit(): void {
    this.buildColumns();
    this.setupWarehouseCascade();
    this.loadFilterOptions();
    this.loadStatistics();
    this.loadTabCounts();
    this.loadData();
  }

  private buildColumns(): void {
    this.columns = [
      [
        {
          header: 'common.order',
          field: '',
          width: '60px',
          customTemplate: this.rowNoColTemplate,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 1,
        },
        {
          header: 'qualityMaintenance.column.goodsCategory',
          field: 'goodsCategoryName',
          width: '160px',
          index: 2,
        },
        {
          header: 'qualityMaintenance.column.goodsName',
          field: 'goodsName',
          width: '320px',
          customTemplate: this.goodsNameColTemplate,
          index: 3,
        },
        {
          header: 'qualityMaintenance.column.serialNo',
          field: 'serialNo',
          width: '140px',
          index: 4,
        },
        {
          header: 'qualityMaintenance.column.siteName',
          field: 'siteName',
          width: '150px',
          index: 5,
        },
        {
          header: 'qualityMaintenance.column.binName',
          field: 'binName',
          width: '130px',
          index: 6,
        },
        {
          header: 'qualityMaintenance.column.importDate',
          field: 'importDate',
          width: '120px',
          customTemplate: this.dateColTemplate,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 7,
        },
        {
          header: 'qualityMaintenance.column.warrantyStartDate',
          field: 'warrantyStartDate',
          width: '130px',
          customTemplate: this.dateColTemplate,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 8,
        },
        {
          header: 'qualityMaintenance.column.warrantyEndDate',
          field: 'warrantyEndDate',
          width: '130px',
          customTemplate: this.dateColTemplate,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 9,
        },
        {
          header: 'qualityMaintenance.column.warrantyMonths',
          field: 'warrantyMonths',
          width: '110px',
          customTemplate: this.warrantyMonthsColTemplate,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 10,
        },
        {
          header: 'qualityMaintenance.column.daysLeft',
          field: 'warrantyEndDate',
          width: '180px',
          customTemplate: this.daysLeftColTemplate,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 11,
        },
        {
          header: 'qualityMaintenance.column.partnerOrg',
          field: 'partnerOrg',
          width: '180px',
          index: 12,
        },
        {
          header: 'qualityMaintenance.column.managingOrg',
          field: 'manufacturer',
          width: '140px',
          index: 13,
        },
        {
          header: 'qualityMaintenance.column.providerOrg',
          field: 'providerOrg',
          width: '180px',
          index: 14,
        },
        {
          header: 'qualityMaintenance.column.lastServiceDate',
          field: 'serviceFromDate',
          width: '130px',
          customTemplate: this.dateColTemplate,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 15,
        },
        {
          header: 'qualityMaintenance.column.serviceCount',
          field: 'serviceCount',
          width: '90px',
          customTemplate: this.serviceCountColTemplate,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 16,
        },
        {
          header: 'qualityMaintenance.column.warrantyState',
          field: 'warrantyState',
          width: '160px',
          customTemplate: this.statusColTemplate,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 17,
        },
      ],
    ];
  }

  private loadFilterOptions(): void {
    this.optionService
      .goodsCategories()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (opts: QualityOption<number>[]) => this.equipmentTypeOptions.set(opts),
        error: () => this.equipmentTypeOptions.set([]),
      });

    this.optionService
      .warehouseTree()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (roots: WarehouseTreeNode[]) => {
          const nodes = new Map<number, WarehouseTreeNode>();
          const sites: QualityOption<number>[] = [];
          const buildings: QualityOption<number>[] = [];
          const bins: QualityOption<number>[] = [];

          const walk = (node: WarehouseTreeNode, path: string[]): void => {
            nodes.set(node.id, node);
            const currentPath = [...path, node.name];
            if (node.whLevel === 'SITE') {
              sites.push({ value: node.id, label: node.name });
            } else if (node.whLevel === 'BUILDING') {
              buildings.push({ value: node.id, label: node.name });
            } else if (node.whLevel === 'COMPARTMENT' || node.whLevel === 'LOT') {
              bins.push({ value: node.id, label: currentPath.slice(-2).join(' / ') || node.name });
            }
            (node.children ?? []).forEach((c) => {
              walk(c, currentPath);
            });
          };
          roots.forEach((r) => {
            walk(r, []);
          });

          this.warehouseNodes = nodes;
          this.allBuildings = buildings;
          this.allBins = bins;

          this.siteOptions.set(sites);
          this.refreshBuildingOptions(this.filterForm.controls.siteId.value);
          this.refreshBinOptions(this.filterForm.controls.buildingId.value);
        },
        error: () => {
          this.siteOptions.set([]);
          this.buildingOptions.set([]);
          this.binOptions.set([]);
        },
      });

    this.service
      .getDistinctProviders('WARRANTY')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (providers: string[]) => {
          const opts: QualityOption<string>[] = (providers ?? []).map((p) => ({
            value: p,
            label: p,
          }));
          this.supplierOptions.set(opts);
        },
        error: () => this.supplierOptions.set([]),
      });
  }

  private setupWarehouseCascade(): void {
    this.filterForm.controls.siteId.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((siteId) => {
        this.refreshBuildingOptions(siteId);
        const currentBuildingId = this.filterForm.controls.buildingId.value;
        if (currentBuildingId && !this.buildingOptions().some((o) => o.value === currentBuildingId)) {
          this.filterForm.controls.buildingId.setValue(null);
        }
      });

    this.filterForm.controls.buildingId.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((buildingId) => {
        this.refreshBinOptions(buildingId);
        const currentBinId = this.filterForm.controls.warehouseId.value;
        if (currentBinId && !this.binOptions().some((o) => o.value === currentBinId)) {
          this.filterForm.controls.warehouseId.setValue(null);
        }
      });
  }

  private refreshBuildingOptions(siteId: number | null): void {
    if (!siteId) {
      this.buildingOptions.set(this.allBuildings);
      return;
    }
    const site = this.warehouseNodes.get(siteId);
    const buildings: QualityOption<number>[] = (site?.children ?? [])
      .filter((n) => n.whLevel === 'BUILDING')
      .map((n) => ({ value: n.id, label: n.name }));
    this.buildingOptions.set(buildings);
  }

  private refreshBinOptions(buildingId: number | null): void {
    if (!buildingId) {
      const siteId = this.filterForm.controls.siteId.value;
      if (siteId) {
        const site = this.warehouseNodes.get(siteId);
        const bins: QualityOption<number>[] = [];
        const walk = (n: WarehouseTreeNode, path: string[]): void => {
          const currentPath = [...path, n.name];
          if (n.whLevel === 'COMPARTMENT' || n.whLevel === 'LOT') {
            bins.push({ value: n.id, label: currentPath.slice(-2).join(' / ') || n.name });
          }
          (n.children ?? []).forEach((c) => {
            walk(c, currentPath);
          });
        };
        (site?.children ?? []).forEach((c) => {
          walk(c, []);
        });
        this.binOptions.set(bins);
        return;
      }
      this.binOptions.set(this.allBins);
      return;
    }
    const building = this.warehouseNodes.get(buildingId);
    const bins: QualityOption<number>[] = [];
    const walk = (n: WarehouseTreeNode, path: string[]): void => {
      const currentPath = [...path, n.name];
      if (n.whLevel === 'COMPARTMENT' || n.whLevel === 'LOT') {
        bins.push({ value: n.id, label: currentPath.join(' / ') });
      }
      (n.children ?? []).forEach((c) => {
        walk(c, currentPath);
      });
    };
    if (building) {
      (building.children ?? []).forEach((c) => {
        walk(c, []);
      });
    }
    this.binOptions.set(bins);
  }

  loadStatistics(): void {
    this.service
      .getWarrantyStatistics()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (stats: WarrantyLookupStatistics) => this.statistics.set(stats),
        error: () => {
          // ignore error
        },
      });
  }

  loadTabCounts(): void {
    const criteria = this.buildCriteria();
    // Đếm phân bố số lượng cho cả 5 tab trên điều kiện lọc (bỏ warrantyState)
    criteria.warrantyState = null;
    this.service
      .countWarrantyTabs(criteria)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (counts: WarrantyLookupStatistics) => this.tabCounts.set(counts),
        error: () => {
          // ignore error
        },
      });
  }

  private buildCriteria(): MaintenanceSearchCriteria {
    const formVal = this.filterForm.getRawValue();

    // Tab trạng thái ghi đè lên bộ lọc trạng thái nếu tab != 'all'
    let stateFilter: string | null = formVal.warrantyState || null;
    if (this.activeStatusTab() !== 'all') {
      stateFilter = this.activeStatusTab();
    }

    return {
      serviceType: 'WARRANTY',
      equipmentCode: formVal.equipmentCode || null,
      equipmentName: formVal.equipmentName || null,
      goodsCategoryId: formVal.equipmentTypeId ?? null,
      siteId: formVal.siteId ?? null,
      buildingId: formVal.buildingId ?? null,
      warehouseId: formVal.warehouseId ?? null,
      partnerOrg: formVal.partnerOrg || null,
      serialNo: formVal.serialNo || null,
      warrantyState: stateFilter,
      warrantyType: formVal.warrantyType || null,
      importDateFrom: toApiDate(formVal.importDateFrom),
      importDateTo: toApiDate(formVal.importDateTo),
      warrantyStartDateFrom: toApiDate(formVal.warrantyStartDateFrom),
      warrantyStartDateTo: toApiDate(formVal.warrantyStartDateTo),
      warrantyEndDateFrom: toApiDate(formVal.warrantyEndDateFrom),
      warrantyEndDateTo: toApiDate(formVal.warrantyEndDateTo),
    };
  }

  loadData(): void {
    this.loading.set(true);
    const params: MaintenanceSearchParams = {
      ...this.buildCriteria(),
      page: this.page() + 1,
      pageSize: this.pageSize(),
    };

    this.service
      .search(params)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res: { content?: MaintenanceRecord[]; totalElements?: number }) => {
          this.rows.set(res?.content ?? []);
          this.totalRecords.set(res?.totalElements ?? 0);
          this.loading.set(false);
        },
        error: (err: unknown) => {
          this.rows.set([]);
          this.totalRecords.set(0);
          this.loading.set(false);
          const response = err as {
            error?: { message?: string; error?: string };
            message?: string;
          };
          const detail = response?.error?.message || response?.error?.error || response?.message || '';
          this.toastService.error(
            this.translate.instant('qualityMaintenance.warrantyLookup.searchFailed'),
            detail,
          );
        },
      });
  }

  private validateDateRanges(): boolean {
    const v = this.filterForm.getRawValue();
    const errorMsg = this.translate.instant('qualityMaintenance.warrantyLookup.filter.dateRangeInvalid');
    if (v.importDateFrom && v.importDateTo && moment(v.importDateFrom).isAfter(moment(v.importDateTo))) {
      this.toastService.error(
        this.translate.instant('qualityMaintenance.warrantyLookup.filter.importDateRange'),
        errorMsg,
      );
      return false;
    }
    if (
      v.warrantyStartDateFrom &&
      v.warrantyStartDateTo &&
      moment(v.warrantyStartDateFrom).isAfter(moment(v.warrantyStartDateTo))
    ) {
      this.toastService.error(
        this.translate.instant('qualityMaintenance.warrantyLookup.filter.warrantyStartDateRange'),
        errorMsg,
      );
      return false;
    }
    if (v.warrantyEndDateFrom && v.warrantyEndDateTo && moment(v.warrantyEndDateFrom).isAfter(moment(v.warrantyEndDateTo))) {
      this.toastService.error(
        this.translate.instant('qualityMaintenance.warrantyLookup.filter.warrantyEndDateRange'),
        errorMsg,
      );
      return false;
    }
    return true;
  }

  handleSearch(): void {
    if (!this.validateDateRanges()) {
      return;
    }
    this.page.set(0);
    const formState = this.filterForm.controls.warrantyState.value;
    this.activeStatusTab.set(formState || 'all');
    this.loadData();
    this.loadTabCounts();
  }

  handleReset(): void {
    this.filterForm.reset({
      equipmentCode: '',
      equipmentName: '',
      equipmentTypeId: null,
      siteId: null,
      partnerOrg: null,
      serialNo: '',
      warrantyState: null,
      warrantyType: null,
      buildingId: null,
      warehouseId: null,
      importDateFrom: null,
      importDateTo: null,
      warrantyStartDateFrom: null,
      warrantyStartDateTo: null,
      warrantyEndDateFrom: null,
      warrantyEndDateTo: null,
    });
    this.refreshBuildingOptions(null);
    this.refreshBinOptions(null);
    this.activeStatusTab.set('all');
    this.page.set(0);
    this.loadData();
    this.loadStatistics();
    this.loadTabCounts();
  }

  handleExport(): void {
    if (!this.validateDateRanges()) {
      return;
    }
    this.exporting.set(true);
    const criteria = this.buildCriteria();

    this.service
      .exportWarrantyLookup(criteria)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (blob: Blob) => {
          this.exporting.set(false);
          const dateStr = new Date().toISOString().slice(0, 10);
          saveAs(blob, `tra_cuu_thong_tin_bao_hanh_${dateStr}.xlsx`);
          this.toastService.success(this.translate.instant('qualityMaintenance.warrantyLookup.exportSuccess'));
        },
        error: () => {
          this.exporting.set(false);
          this.toastService.error(this.translate.instant('qualityMaintenance.warrantyLookup.exportFailed'));
        },
      });
  }

  handleStatusTabPick(key: string | null | undefined): void {
    if (key == null) {
      keepSelectButtonValue(this.statusTabPick, this.activeStatusTab());
      return;
    }
    this.handleStatusTabChange(key);
  }

  handleStatusTabChange(key: string): void {
    this.activeStatusTab.set(key);
    this.filterForm.controls.warrantyState.setValue(key === 'all' ? null : key, { emitEvent: false });
    this.page.set(0);
    this.loadData();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.page.set(event.page ?? 0);
    this.pageSize.set(event.rows ?? 10);
    this.loadData();
  }

  openDetail(row: MaintenanceRecord): void {
    this.dialogService.openDialog(
      WarrantyDetailDialogComponent,
      { row },
      { width: '950px' },
    ).subscribe();
  }

  rowNumber(target: MaintenanceRecord | number): number {
    if (typeof target === 'number' && !Number.isNaN(target)) {
      return this.page() * this.pageSize() + target + 1;
    }
    if (target && typeof target === 'object') {
      const idx = this.rows().indexOf(target);
      if (idx >= 0) {
        return this.page() * this.pageSize() + idx + 1;
      }
    }
    return 1;
  }

  composedEquipmentName(row?: MaintenanceRecord | null): string {
    if (!row) {
      return '—';
    }
    const name = row.goodsName || row.goodsCategoryName || '—';
    const code = row.equipmentCode ? ` (${row.equipmentCode})` : '';
    const year = row.manufactureYear || '—';
    const origin = row.origin || '—';
    const yearLabel = this.translate.instant('qualityMaintenance.warrantyLookup.equipmentYear');
    const originLabel = this.translate.instant('qualityMaintenance.warrantyLookup.equipmentOrigin');
    return `${name}${code} - ${yearLabel} ${year} - ${originLabel} ${origin}`;
  }

  displayDate(val?: string | null): string {
    return formatDate(val, false) || '—';
  }

  statusBadge(val?: string | null): StatusType {
    return warrantyStateBadge(val);
  }

  statusLabel(val?: string | null): string {
    if (!val) {
      return '—';
    }
    const stateKeyMap: Record<string, string> = {
      [MAINTENANCE_WARRANTY_STATE.NOT_STARTED]: 'qualityMaintenance.warrantyLookup.warrantyStateText.notStarted',
      [MAINTENANCE_WARRANTY_STATE.ACTIVE]: 'qualityMaintenance.warrantyLookup.warrantyStateText.active',
      [MAINTENANCE_WARRANTY_STATE.NEAR_EXPIRY]: 'qualityMaintenance.warrantyLookup.warrantyStateText.nearExpiry',
      [MAINTENANCE_WARRANTY_STATE.EXPIRED]: 'qualityMaintenance.warrantyLookup.warrantyStateText.expired',
    };
    const key = stateKeyMap[val];
    return key ? this.translate.instant(key) : (getWarrantyStateLabel(val) || val);
  }

  getDaysLeftInfo(row: MaintenanceRecord): { text: string; isOverdue: boolean } {
    const today = new Date();
    today.setHours(0, 0, 0, 0);

    if (row.warrantyStartDate) {
      const start = new Date(row.warrantyStartDate);
      start.setHours(0, 0, 0, 0);
      if (start > today) {
        const diffDays = Math.round((start.getTime() - today.getTime()) / 86_400_000);
        return {
          text: this.translate.instant('qualityMaintenance.warrantyLookup.daysLeftText.notStarted', { days: diffDays }),
          isOverdue: false,
        };
      }
    }

    const diff = warrantyDaysLeft(row.warrantyEndDate, today);
    if (diff == null) {
      return { text: '—', isOverdue: false };
    }
    if (diff < 0) {
      return {
        text: this.translate.instant('qualityMaintenance.warrantyLookup.daysLeftText.expired', { days: Math.abs(diff) }),
        isOverdue: true,
      };
    }
    if (diff === 0) {
      return {
        text: this.translate.instant('qualityMaintenance.warrantyLookup.daysLeftText.today'),
        isOverdue: false,
      };
    }
    return {
      text: this.translate.instant('qualityMaintenance.warrantyLookup.daysLeftText.remaining', { days: diff }),
      isOverdue: false,
    };
  }

  getTabBadgeCount(key: string): number {
    const s = this.tabCounts();
    switch (key) {
      case 'all':
        return s.totalEquipment;
      case MAINTENANCE_WARRANTY_STATE.ACTIVE:
        return s.activeWarranty;
      case MAINTENANCE_WARRANTY_STATE.NOT_STARTED:
        return s.notStartedWarranty;
      case MAINTENANCE_WARRANTY_STATE.NEAR_EXPIRY:
        return s.nearExpiryWarranty;
      case MAINTENANCE_WARRANTY_STATE.EXPIRED:
        return s.expiredWarranty;
      default:
        return 0;
    }
  }
}
