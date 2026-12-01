import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  type OnInit,
  signal,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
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
import { RowActionsComponent, type RowActionMenuItem } from '@components/row-actions/row-actions.component';
import type { ProcessOption } from '@core/services/process-option.service';
import { ProcessContextBarComponent } from '@features/document-dynamic/components/process-context-bar/process-context-bar.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate, toApiDate } from '@utils/format-date';
import { getBinCardApprovalStatusLabel, BIN_CARD_PAGE_SIZE_OPTIONS } from '../../constants/bin-card-common.const';
import { ApprovalStatusBadgeDirective } from '../../../shared/directives/approval-status-badge.directive';
import type { BinCardDialogMode } from '../../dto/bin-card-common.dto';
import { STOCK_CARD_STATUS_OPTIONS } from '../../../stock-card/constants/stock-card.const';
import { formatQty } from '../../../stock-card/utils/stock-card.util';
import type { StorageFlow } from '../../../shared/dto/storage-common.dto';
import { BinCardFacade } from '../../bin-card.facade';
import {
  BIN_CARD_DIRECTION_OPTIONS,
  BIN_CARD_LABEL,
  BIN_CARD_MAX_LENGTH,
  BIN_CARD_PERMISSION,
  directionLabel,
} from '../../constants/bin-card.const';
import type { BinCardFormData, BinCardRecord, BinCardSavedResult } from '../../dto/bin-card.dto';
import { BinCardDetailComponent } from '../bin-card-detail/bin-card-detail.component';
import { BIN_CARD_LIST_COLUMNS } from './bin-card-list.const';

/**
 * Màn **Thẻ kho** (menu Quản lý nhập hàng › Lưu kho › Thẻ kho, id `lk-the-nk`).
 *
 * Bám prototype `Luu-kho/The-nhap-kho-luong-thuc` + `The-nhap-kho-vat-tu`: 2 màn cùng thiết kế nên
 * dùng chung component này. Menu trỏ route `the-kho` (không có `data.flow`): khung **LOẠI HÀNG** đầu trang liệt
 * kê mọi loại hàng đang hoạt động (prototype `showNhapHangLoaiHangShell`). Hai route `the-kho-luong-thuc` /
 * `the-kho-vat-tu` mang key `data.flow` thì chỉ liệt kê loại hàng của luồng đó. Danh sách và trang chi tiết là
 * 2 vùng thay nhau (`viewMode`), không phải popup.
 */
@Component({
  selector: 'dtnn-bin-card-list',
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
    ProcessContextBarComponent,
    BinCardDetailComponent,
  ],
  templateUrl: './bin-card-list.component.html',
  styleUrl: './bin-card-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BinCardListComponent implements OnInit {
  readonly facade = inject(BinCardFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute);

  /** Key màn từ route (`data.flow`): BULK = Lương thực · Muối, EQUIPMENT = Vật tư. */
  private readonly screenFlow = (this.route.snapshot.data['flow'] ?? null) as StorageFlow | null;
  readonly screenTitle = this.screenFlow ? BIN_CARD_LABEL.listTitleByFlow[this.screenFlow] : BIN_CARD_LABEL.listTitle;

  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('qtyColTemplate', { static: true }) qtyColTemplate!: TemplateRef<unknown>;
  @ViewChild('lineUnitPriceColTemplate', { static: true }) lineUnitPriceColTemplate!: TemplateRef<unknown>;
  @ViewChild('lineQtyColTemplate', { static: true }) lineQtyColTemplate!: TemplateRef<unknown>;
  @ViewChild('lineStockQtyColTemplate', { static: true }) lineStockQtyColTemplate!: TemplateRef<unknown>;
  @ViewChild('directionColTemplate', { static: true }) directionColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly label = BIN_CARD_LABEL;
  readonly maxLength = BIN_CARD_MAX_LENGTH;
  readonly pageSizeOptions = BIN_CARD_PAGE_SIZE_OPTIONS;
  readonly statusOptions = STOCK_CARD_STATUS_OPTIONS;
  readonly directionOptions = BIN_CARD_DIRECTION_OPTIONS;

  readonly advancedFilterVisible = signal(false);

  /** Pill Loại hàng — `ProcessContextBarComponent` giữ giá trị chuỗi, id loại hàng đổi sang chuỗi ở đây. */
  readonly goodsOptions = computed<ProcessOption[]>(() =>
    this.facade.goodsCategories().map((option) => ({ id: option.id, value: String(option.id), label: option.categoryName })),
  );
  readonly goodsValue = computed(() => {
    const id = this.facade.goodsCategoryId();
    return id == null ? null : String(id);
  });

  /**
   * Dòng hiển thị của bảng. `disabled` là cờ của `cdtnn-table`: dòng có `disabled: true` bị khóa ô chọn. Chỉ Dự thảo
   * chọn được, các trạng thái khác khóa ngay từ đầu. Cờ chỉ phục vụ bảng nên gắn ở đây, không đưa vào `BinCardRecord`.
   */
  readonly rows = computed(() =>
    this.facade.list().map((row) => ({ ...row, disabled: !BIN_CARD_PERMISSION.canEdit(row.approvalStatus) })),
  );

  columns: ColumnDefinition[][] = [];
  selectedRows: BinCardRecord[] = [];

  handleSelectionChange(rows: BinCardRecord[]): void {
    this.selectedRows = (rows ?? []).filter((row) => BIN_CARD_PERMISSION.canEdit(row.approvalStatus));
  }

  /**
   * Menu ⋮ cột Thao tác theo trạng thái dòng (`the-kho.md` §"Thao tác trên từng dòng").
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
    voucherDirection: [null as string | null],
    voucherNo: [''],
    approvalStatus: [null as string | null],
    cardDateFrom: [null as Date | null],
    cardDateTo: [null as Date | null],
  });

  get allPlaceHolder(): string {
    return this.translate.instant('common.all');
  }

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    this.facade.init(this.screenFlow);
    this.columns = BIN_CARD_LIST_COLUMNS({
      date: this.dateColTemplate,
      qty: this.qtyColTemplate,
      lineUnitPrice: this.lineUnitPriceColTemplate,
      lineQty: this.lineQtyColTemplate,
      lineStockQty: this.lineStockQtyColTemplate,
      direction: this.directionColTemplate,
      status: this.statusColTemplate,
      action: this.actionColTemplate,
    });
  }

  handleGoodsCategoryChange(value: string | null): void {
    const goodsCategoryId = value == null ? null : Number(value);
    if (goodsCategoryId == null || goodsCategoryId === this.facade.goodsCategoryId()) {
      return;
    }
    this.facade.changeGoodsCategory(goodsCategoryId);
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  handleSearch(): void {
    const filter = this.filterForm.getRawValue();
    this.facade.search({
      keyword: this.quickForm.getRawValue().keyword,
      goodsName: filter.goodsName,
      voucherDirection: filter.voucherDirection,
      voucherNo: filter.voucherNo,
      approvalStatus: filter.approvalStatus,
      cardDateFrom: toApiDate(filter.cardDateFrom),
      cardDateTo: toApiDate(filter.cardDateTo),
    });
  }

  handleReset(): void {
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({
      goodsName: '',
      voucherDirection: null,
      voucherNo: '',
      approvalStatus: null,
      cardDateFrom: null,
      cardDateTo: null,
    });
    this.facade.resetFilter();
  }

  handleExport(): void {
    this.facade.exportList();
  }

  handleSummarize(): void {
    this.facade.summarize();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleView(row: BinCardRecord): void {
    this.facade.openView(row);
  }

  handleEdit(row: BinCardRecord): void {
    this.facade.openUpdate(row);
  }

  canEdit(row: BinCardRecord): boolean {
    return BIN_CARD_PERMISSION.canEdit(row?.approvalStatus);
  }

  rowMenu(row: BinCardRecord): RowActionMenuItem[] {
    const status = row?.approvalStatus;
    if (BIN_CARD_PERMISSION.canSubmit(status)) {
      return this.draftRowMenu;
    }
    if (BIN_CARD_PERMISSION.isPending(status)) {
      return this.pendingRowMenu;
    }
    if (BIN_CARD_PERMISSION.canCancel(status, row?.cancellable)) {
      return this.approvedRowMenu;
    }
    return this.noRowMenu;
  }

  handleRowMenuAction(action: string, row: BinCardRecord): void {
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
  readonly formData = computed<BinCardFormData>(() => {
    const viewMode = this.facade.viewMode();
    return {
      mode: toDialogMode(viewMode),
      goodsCategoryId: this.facade.goodsCategoryId(),
      editData: this.facade.editingRow() ?? undefined,
    };
  });

  handleFormSaved(result: BinCardSavedResult): void {
    this.facade.handleFormSaved(result);
  }

  displayDate(value?: string | null): string {
    return formatDate(value, false);
  }

  displayQty(value?: number | null): string {
    return formatQty(value);
  }

  /** Giá trị của từng dòng hàng nối bằng "; "; thẻ ≤ 1 dòng thì dùng giá trị của bản ghi. */
  lineValues(row: BinCardRecord, key: 'unitPrice' | 'qty' | 'stockQty', fallback?: number | null): string {
    const lines = row?.lines ?? [];
    if (lines.length <= 1) {
      return formatQty(fallback) || '—';
    }
    return lines.map((line) => formatQty(line[key]) || '—').join('; ');
  }

  displayDirection(value?: string | null): string {
    return directionLabel(value);
  }

  approvalLabel(value?: string | null): string {
    return getBinCardApprovalStatusLabel(value);
  }
}

function toDialogMode(viewMode: string): BinCardDialogMode {
  if (viewMode === 'create') {
    return 'add';
  }
  return viewMode === 'update' ? 'edit' : 'view';
}
