import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  OnInit,
  signal,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmTextDirective,
  CmmTooltipDirective,
  CmmTreeComponent,
  CmmTreeSelectComponent,
  ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { formatNumber } from '@utils/format-number';
import type { TreeNode } from 'primeng/api';
import type { TreeNodeSelectEvent } from 'primeng/tree';
import { NO_MATCH_GOODS_ID, STOCK_INVENTORY_PAGE_SIZE_OPTIONS } from '../../constants/stock-inventory.const';
import {
  goodsSelectionLabel,
  goodsSelectionTooltip,
  representativeNodes,
  selectedGoodsIds,
} from '../../constants/stock-inventory.util';
import type { StockInventory } from '../../dto/stock-inventory.dto';
import { StockInventoryFacade } from '../../stock-inventory.facade';
import { STOCK_INVENTORY_COLUMNS, STOCK_INVENTORY_SERIAL_COLUMNS } from './stock-inventory-list.const';

/** Độ dài tối đa ô tìm nhanh — khớp chặn 255 ký tự ở backend. */
const KEYWORD_MAX_LENGTH = 255;

/**
 * Màn **Tra cứu hàng tồn kho** (`Document/business/docs/tra-cuu/tra-cuu-hang-ton-kho.md`).
 *
 * 6 vùng: A tiêu đề · B thanh công cụ · C lọc nâng cao (ẩn mặc định) · D cây kho cố định bên trái ·
 * E bảng tồn · F danh sách serial của dòng đang chọn.
 */
@Component({
  selector: 'cdtnn-stock-inventory-list',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    CmmSearchInputComponent,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmTooltipDirective,
    CmmTreeComponent,
    CmmTreeSelectComponent,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
  ],
  templateUrl: './stock-inventory-list.component.html',
  styleUrl: './stock-inventory-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockInventoryListComponent implements OnInit {
  readonly facade = inject(StockInventoryFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);

  @ViewChild('totalQtyTemplate', { static: true }) totalQtyTemplate!: TemplateRef<unknown>;
  @ViewChild('numberTemplate', { static: true }) numberTemplate!: TemplateRef<unknown>;
  @ViewChild('dateTemplate', { static: true }) dateTemplate!: TemplateRef<unknown>;
  @ViewChild('exportStatusTemplate', { static: true }) exportStatusTemplate!: TemplateRef<unknown>;
  @ViewChild('reasonTemplate', { static: true }) reasonTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = STOCK_INVENTORY_PAGE_SIZE_OPTIONS;
  readonly keywordMaxLength = KEYWORD_MAX_LENGTH;

  /** Vùng C ẩn mặc định (§2); bấm "Tra cứu" vẫn giữ mở (§5.1). */
  readonly advancedFilterVisible = signal(false);

  readonly quickForm = this.fb.group({ keyword: [''] });

  /** Lựa chọn đang tick ở ô cây hàng hóa — `cmm-treeselect` không phải form control nên buộc 2 chiều qua `[(value)]`. */
  readonly goodsSelection = signal<TreeNode<number | null>[]>([]);

  /** Lựa chọn ĐÃ ÁP DỤNG — chỉ đổi khi bấm "Tra cứu" / "Làm mới" (§2: bấm Tra cứu mới áp dụng). */
  private appliedGoodsIds: number[] = [];

  private readonly goodsRepresentatives = computed(() =>
    representativeNodes(this.facade.goodsTree(), this.goodsSelection() ?? []),
  );
  readonly goodsLabel = computed(() => goodsSelectionLabel(this.goodsRepresentatives()));
  readonly goodsTooltip = computed(() => goodsSelectionTooltip(this.goodsRepresentatives()));

  /** Tiêu đề vùng F: mặt hàng + số lượng + ĐVT (§8.2). */
  readonly serialTitleParams = computed(() => {
    const row = this.facade.selectedRow();
    return {
      goods: row?.goodsName ?? '',
      qty: formatNumber(row?.totalQty ?? 0, 3),
      uom: row?.uom ?? '',
    };
  });

  /** Tô dòng đang chọn (§7.3) — so theo ID vì mỗi lần nạp lại là object mới. */
  readonly isSelectedRow = (row: StockInventory): boolean => row.id === this.facade.selectedRow()?.id;

  columns: ColumnDefinition[][] = [];
  serialColumns: ColumnDefinition[][] = [];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    this.columns = STOCK_INVENTORY_COLUMNS(this.totalQtyTemplate, this.numberTemplate);
    this.serialColumns = STOCK_INVENTORY_SERIAL_COLUMNS(
      this.dateTemplate,
      this.exportStatusTemplate,
      this.reasonTemplate,
    );
    this.facade.init();
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  /** Tìm nhanh — giao với điều kiện hàng hóa đã áp dụng và nhánh kho đang chọn (BR9). */
  handleSearch(): void {
    this.facade.search({ keyword: this.keyword(), goodsIds: this.appliedGoodsIds });
  }

  /** Nút "Tra cứu" của vùng C — áp dụng lựa chọn hàng hóa, giữ vùng C mở. */
  handleApplyFilter(): void {
    const selection = this.goodsSelection() ?? [];
    const ids = selectedGoodsIds(selection);
    this.appliedGoodsIds = selection.length && !ids.length ? [NO_MATCH_GOODS_ID] : ids;
    this.handleSearch();
  }

  /** Nút ↻ — xoá điều kiện hàng hóa, KHÔNG đụng nhánh kho (§5.1). */
  handleResetFilter(): void {
    this.goodsSelection.set([]);
    this.handleApplyFilter();
  }

  /** Nút "Bỏ chọn" trong panel — chỉ xoá lựa chọn, chưa áp dụng tới khi bấm "Tra cứu". */
  handleClearGoods(): void {
    this.goodsSelection.set([]);
  }

  handleWarehouseSelect(event: TreeNodeSelectEvent): void {
    this.facade.selectWarehouse(event.node as TreeNode<number>);
  }

  handleExport(): void {
    this.facade.export();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  /** `onClickRecord` của cdtnn-table phát `Record<string, unknown>` — dữ liệu chính là dòng `StockInventory` đã nạp. */
  handleRowClick(row: Record<string, unknown>): void {
    this.facade.selectRow(row as unknown as StockInventory);
  }

  handleSerialPageChange(event: CDTNNPaginatorState): void {
    this.facade.changeSerialPage(event);
  }

  handleCloseSerial(): void {
    this.facade.closeSerialPanel();
  }

  /** SL tồn/SL có thể xuất/SL tạm giữ: `NUMBER(18,3)` ⇒ hiện tối đa 3 số lẻ, không cắt bớt khối lượng. */
  displayQty(value?: number | null): string {
    return formatNumber(value ?? 0, 3);
  }

  displayDate(value?: string | null): string {
    return formatDate(value);
  }

  private keyword(): string {
    return (this.quickForm.getRawValue().keyword ?? '').trim();
  }
}
