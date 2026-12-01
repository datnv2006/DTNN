import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  DestroyRef,
  inject,
  type OnInit,
  signal,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import {
  CDTNNPaginatorModule,
  type CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { type BulkAction, BulkActionBarComponent } from '@components/bulk-action-bar/bulk-action-bar.component';
import { RowActionsComponent, type RowActionMenuItem } from '@components/row-actions/row-actions.component';
import type { ProcessOption } from '@core/services/process-option.service';
import { ProcessContextBarComponent } from '@features/document-dynamic/components/process-context-bar/process-context-bar.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate, toApiDate } from '@utils/format-date';
import { getStockCardApprovalStatusLabel, STOCK_CARD_PAGE_SIZE_OPTIONS } from '../../constants/stock-card-common.const';
import { ApprovalStatusBadgeDirective } from '../../../shared/directives/approval-status-badge.directive';
import type { StockCardDialogMode, StockCardOption } from '../../dto/stock-card-common.dto';
import { StockCardOptionService } from '../../services/stock-card-option.service';
import { StockCardWarehouseTreeIndex, STOCK_CARD_WH_LEVEL } from '../../utils/warehouse-tree.util';
import {
  STOCK_CARD_LABEL,
  STOCK_CARD_MAX_LENGTH,
  STOCK_CARD_PERMISSION,
  STOCK_CARD_STATUS_OPTIONS,
} from '../../constants/stock-card.const';
import type { StockCardFlow, StockCardFormData, StockCardRecord, StockCardSavedResult } from '../../dto/stock-card.dto';
import { StockCardFacade } from '../../stock-card.facade';
import { formatDateTimeMinute, formatQty } from '../../utils/stock-card.util';
import { StockCardDetailComponent } from '../stock-card-detail/stock-card-detail.component';
import { STOCK_CARD_LIST_COLUMNS } from './stock-card-list.const';

/**
 * Màn **Thẻ kiểm kê** (menu Quản lý nhập hàng › Lưu kho › Thẻ kiểm kê, id `lk-the-kk`).
 *
 * Bám prototype `Luu-kho/The-kiem-ke-luong-thuc` + `The-kiem-ke-vat-tu`: dùng chung component này. Menu trỏ
 * route `the-kiem-ke` (không có `data.flow`): khung **LOẠI HÀNG** đầu trang liệt kê mọi loại hàng đang hoạt
 * động (prototype `showNhapHangLoaiHangShell`). Hai route `the-kiem-ke-luong-thuc` / `the-kiem-ke-vat-tu` mang key
 * `data.flow` thì chỉ liệt kê loại hàng của luồng đó. Danh sách và trang chi tiết là 2 vùng thay nhau
 * (`viewMode`), không phải popup.
 */
@Component({
  selector: 'dtnn-stock-card-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    ApprovalStatusBadgeDirective,
    RowActionsComponent,
    BulkActionBarComponent,
    ProcessContextBarComponent,
    StockCardDetailComponent,
  ],
  templateUrl: './stock-card-list.component.html',
  styleUrl: './stock-card-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockCardListComponent implements OnInit {
  readonly facade = inject(StockCardFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private readonly optionService = inject(StockCardOptionService);
  private readonly route = inject(ActivatedRoute);

  /** Key màn từ route (`data.flow`): BULK = Lương thực · Muối, EQUIPMENT = Vật tư. */
  private readonly screenFlow = (this.route.snapshot.data['flow'] ?? null) as StockCardFlow | null;
  readonly screenTitle = this.screenFlow ? STOCK_CARD_LABEL.titleByFlow[this.screenFlow] : STOCK_CARD_LABEL.title;

  @ViewChild('linkColTemplate', { static: true }) linkColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('qtyColTemplate', { static: true }) qtyColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly label = STOCK_CARD_LABEL;
  readonly maxLength = STOCK_CARD_MAX_LENGTH;
  readonly pageSizeOptions = STOCK_CARD_PAGE_SIZE_OPTIONS;
  readonly statusOptions = STOCK_CARD_STATUS_OPTIONS;

  readonly advancedFilterVisible = signal(false);
  readonly siteOptions = signal<StockCardOption<number>[]>([]);
  readonly buildingOptions = signal<StockCardOption<number>[]>([]);
  private tree = new StockCardWarehouseTreeIndex([]);

  /** Pill Loại hàng — `ProcessContextBarComponent` giữ giá trị chuỗi, id loại hàng đổi sang chuỗi ở đây. */
  readonly goodsOptions = computed<ProcessOption[]>(() =>
    this.facade.goodsCategories().map((option) => ({ id: option.id, value: String(option.id), label: option.categoryName })),
  );
  readonly goodsValue = computed(() => {
    const id = this.facade.goodsCategoryId();
    return id == null ? null : String(id);
  });

  /**
   * Dòng hiển thị của bảng. `disabled` là cờ của `cdtnn-table`: dòng có `disabled: true` bị khóa ô chọn. Chỉ Dự thảo mới
   * chọn được (xóa hàng loạt — the-kiem-ke.md:48), các trạng thái khác khóa ngay từ đầu thay vì cho tick rồi gỡ im lặng.
   * Cờ chỉ phục vụ bảng nên gắn ở đây, không đưa vào `StockCardRecord`.
   */
  readonly rows = computed(() =>
    this.facade.list().map((row) => ({ ...row, disabled: !STOCK_CARD_PERMISSION.canDelete(row.approvalStatus) })),
  );

  columns: ColumnDefinition[][] = [];
  selectedRows: StockCardRecord[] = [];

  readonly bulkActions: BulkAction[] = [
    { labelKey: 'common.delete', key: 'delete', icon: 'pi pi-trash', severity: 'danger', outlined: true },
  ];

  /**
   * Menu ⋮ cột Thao tác theo trạng thái dòng (`the-kiem-ke.md` §"Thao tác trên từng dòng").
   * Mảng HẰNG theo trạng thái — không dựng mới trong template (tránh lỗi phải bấm 2 lần, xem
   * doc `RowActionsComponent.primeMenuItems`).
   */
  private readonly draftRowMenu: RowActionMenuItem[] = [
    { labelKey: 'qualityWorkflow.action.submit', icon: 'pi pi-send', action: 'submit' },
  ];
  private readonly pendingRowMenu: RowActionMenuItem[] = [
    { labelKey: 'qualityWorkflow.action.approve', icon: 'pi pi-check', action: 'approve' },
    { labelKey: 'qualityWorkflow.action.reject', icon: 'pi pi-ban', action: 'reject' },
  ];
  private readonly approvedRowMenu: RowActionMenuItem[] = [
    { labelKey: 'qualityWorkflow.action.cancelDoc', icon: 'pi pi-times-circle', action: 'cancelApproved' },
  ];
  private readonly noRowMenu: RowActionMenuItem[] = [];

  readonly quickForm = this.fb.group({ keyword: [''] });

  readonly filterForm = this.fb.group({
    goodsName: [''],
    siteId: [null as number | null],
    buildingId: [null as number | null],
    approvalStatus: [null as string | null],
    cutoffFrom: [null as Date | null],
    cutoffTo: [null as Date | null],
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
    this.facade.init(this.screenFlow);
    this.columns = STOCK_CARD_LIST_COLUMNS({
      link: this.linkColTemplate,
      date: this.dateColTemplate,
      qty: this.qtyColTemplate,
      status: this.statusColTemplate,
      action: this.actionColTemplate,
    });
    this.loadWarehouseOptions();
  }

  private loadWarehouseOptions(): void {
    this.optionService
      .warehouseTree()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (roots) => {
          this.tree = new StockCardWarehouseTreeIndex(roots);
          this.siteOptions.set(this.tree.optionsByLevel(STOCK_CARD_WH_LEVEL.SITE));
        },
        error: () => this.siteOptions.set([]),
      });
    this.filterForm
      .get('siteId')
      ?.valueChanges.pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((siteId) => {
        this.filterForm.get('buildingId')?.setValue(null, { emitEvent: false });
        this.buildingOptions.set(siteId == null ? [] : this.tree.optionsByLevel(STOCK_CARD_WH_LEVEL.BUILDING, siteId));
      });
  }

  handleGoodsCategoryChange(value: string | null): void {
    const goodsCategoryId = value == null ? null : Number(value);
    if (goodsCategoryId == null || goodsCategoryId === this.facade.goodsCategoryId()) {
      return;
    }
    this.selectedRows = [];
    this.facade.changeGoodsCategory(goodsCategoryId);
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  handleSearch(): void {
    const filter = this.filterForm.getRawValue();
    this.selectedRows = [];
    this.facade.search({
      keyword: this.quickForm.getRawValue().keyword,
      goodsName: filter.goodsName,
      siteId: filter.siteId,
      buildingId: filter.buildingId,
      approvalStatus: filter.approvalStatus,
      cutoffFrom: toApiDate(filter.cutoffFrom),
      cutoffTo: toApiDate(filter.cutoffTo),
    });
  }

  handleReset(): void {
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({
      goodsName: '',
      siteId: null,
      buildingId: null,
      approvalStatus: null,
      cutoffFrom: null,
      cutoffTo: null,
    });
    this.selectedRows = [];
    this.facade.resetFilter();
  }

  handleExport(): void {
    this.facade.exportList();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.selectedRows = [];
    this.facade.changePage(event);
  }

  /** Chỉ Dự thảo mới xóa được — bỏ các dòng khác khỏi tập chọn thay vì để backend báo lỗi. */
  handleSelectionChange(rows: StockCardRecord[]): void {
    this.selectedRows = (rows ?? []).filter((row) => STOCK_CARD_PERMISSION.canDelete(row.approvalStatus));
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

  handleAdd(): void {
    this.facade.openCreate();
  }

  handleView(row: StockCardRecord): void {
    this.facade.openView(row);
  }

  handleEdit(row: StockCardRecord): void {
    this.facade.openUpdate(row);
  }

  handleDelete(row: StockCardRecord): void {
    this.facade.confirmDelete(row);
  }

  canEdit(row: StockCardRecord): boolean {
    return STOCK_CARD_PERMISSION.canEdit(row?.approvalStatus);
  }

  canDelete(row: StockCardRecord): boolean {
    return STOCK_CARD_PERMISSION.canDelete(row?.approvalStatus);
  }

  rowMenu(row: StockCardRecord): RowActionMenuItem[] {
    const status = row?.approvalStatus;
    if (STOCK_CARD_PERMISSION.canSubmit(status)) {
      return this.draftRowMenu;
    }
    if (STOCK_CARD_PERMISSION.isPending(status)) {
      return this.pendingRowMenu;
    }
    if (STOCK_CARD_PERMISSION.canCancel(status, row?.cancellable)) {
      return this.approvedRowMenu;
    }
    return this.noRowMenu;
  }

  handleRowMenuAction(action: string, row: StockCardRecord): void {
    switch (action) {
      case 'submit':
        this.facade.openSubmitDialog(row);
        break;
      case 'approve':
        this.facade.openApproveDialog(row);
        break;
      case 'reject':
        this.facade.openRejectDialog(row);
        break;
      case 'cancelApproved':
        this.facade.openCancelDialog(row);
        break;
    }
  }

  /** `computed` chứ không phải hàm: trả object mới mỗi lượt change detection là trang chi tiết nạp lại liên tục. */
  readonly formData = computed<StockCardFormData>(() => {
    const viewMode = this.facade.viewMode();
    return {
      mode: toDialogMode(viewMode),
      goodsCategoryId: this.facade.goodsCategoryId(),
      flow: this.facade.flow(),
      editData: this.facade.editingRow() ?? undefined,
    };
  });

  handleFormSaved(result: StockCardSavedResult): void {
    this.facade.handleFormSaved(result);
  }

  displayDateTime(value?: string | null): string {
    return formatDateTimeMinute(value);
  }

  displayDate(value?: string | null): string {
    return formatDate(value, false);
  }

  displayQty(value?: number | null): string {
    return formatQty(value);
  }

  approvalLabel(value?: string | null): string {
    return getStockCardApprovalStatusLabel(value);
  }
}

function toDialogMode(viewMode: string): StockCardDialogMode {
  if (viewMode === 'create') {
    return 'add';
  }
  return viewMode === 'update' ? 'edit' : 'view';
}
