import { Injectable, inject } from '@angular/core';
import type { CDTNNPaginatorState } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import type { TreeNode } from 'primeng/api';
import { saveBlobResponse } from '../../report-config/shared/services/file-download.util';
import { STOCK_INVENTORY_EXPORT_FILE } from './constants/stock-inventory.const';
import { buildGoodsTree, buildWarehouseTree, linkParents } from './constants/stock-inventory.util';
import type { StockInventory, StockInventoryCriteria } from './dto/stock-inventory.dto';
import { StockInventoryService } from './services/stock-inventory.service';
import { StockInventoryStore } from './store/stock-inventory.store';

/**
 * Điều phối màn Tra cứu hàng tồn kho (`tra-cuu-hang-ton-kho.md`).
 *
 * Ba chiều lọc giao nhau (BR9): từ khoá + hàng hóa giữ ở `criteria`, nhánh kho giữ ở store. Mỗi lần
 * danh sách nạp lại: về trang đã chọn, **tự chọn dòng đầu** (BR11) — dòng có serial thì mở luôn vùng F.
 */
@Injectable()
export class StockInventoryFacade extends FacadeRegistry {
  private readonly service = inject(StockInventoryService);
  private readonly store = inject(StockInventoryStore);

  private criteria: Omit<StockInventoryCriteria, 'warehouseId'> = {};

  /**
   * Số thứ tự lượt gọi — bấm nhánh/lật trang/chọn dòng liên tiếp thì phản hồi có thể về lệch thứ tự;
   * chỉ nhận phản hồi của lượt MỚI NHẤT, kẻo danh sách cũ đè danh sách mới (BR11) hay serial dòng A hiện dưới dòng B.
   */
  private listSeq = 0;
  private serialSeq = 0;

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly selectedRow = this.store.getSelectedRow;
  readonly warehouseTree = this.store.getWarehouseTree;
  readonly selectedWarehouse = this.store.getSelectedWarehouse;
  readonly goodsTree = this.store.getGoodsTree;
  readonly serialPanelOpen = this.store.getSerialPanelOpen;
  readonly serials = this.store.getSerials;
  readonly serialTotal = this.store.getSerialTotal;
  readonly serialPage = this.store.getSerialPage;
  readonly serialPageSize = this.store.getSerialPageSize;

  /** Nạp 2 cây; cây kho xong thì chọn sẵn nhánh đầu tiên (BR10) rồi mới tra — cây luôn đứng tại một nhánh (BR8). */
  init(): void {
    this.service.goodsTree().subscribe({
      next: (categories) => this.store.setGoodsTree(linkParents(buildGoodsTree(categories))),
    });
    this.service.warehouseTree().subscribe({
      next: (roots) => {
        const tree = buildWarehouseTree(roots);
        if (tree.length) {
          tree[0].expanded = true;
        }
        this.store.setWarehouseTree(tree);
        this.store.setSelectedWarehouse(tree[0] ?? null);
        this.fetchList();
      },
    });
  }

  /** Facade sống theo route ⇒ phải xoá điều kiện cũ, kẻo quay lại màn vẫn lọc theo từ khoá lần trước. */
  destroy(): void {
    this.criteria = {};
    this.store.reset();
  }

  /** Tìm nhanh / Tra cứu / Làm mới điều kiện — giữ nguyên nhánh kho, về trang 1. */
  search(criteria: Omit<StockInventoryCriteria, 'warehouseId'>): void {
    this.criteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /** Bấm nhánh kho: lọc ngay, về trang 1. Bấm lại nhánh đang chọn thì giữ nguyên, không lọc lại (§6.3). */
  selectWarehouse(node: TreeNode<number>): void {
    if (node.key === this.store.getSelectedWarehouse()?.key) {
      return;
    }
    this.store.setSelectedWarehouse(node);
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /** `CDTNNPaginatorState.currentPage` 1-based, store 0-based. */
  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, (event.currentPage ?? 1) - 1));
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  /** Mọi dòng chọn được; dòng có serial mở vùng F, dòng không có serial đóng vùng F (§7.3). */
  selectRow(row: StockInventory): void {
    this.store.setSelectedRow(row);
    if (!row.manageSerial) {
      this.store.setSerialPanelOpen(false);
      return;
    }
    this.store.setSerialPanelOpen(true);
    this.store.setSerialPage(0);
    this.fetchSerials();
  }

  closeSerialPanel(): void {
    this.store.setSerialPanelOpen(false);
  }

  changeSerialPage(event: CDTNNPaginatorState): void {
    this.store.setSerialPage(Math.max(0, (event.currentPage ?? 1) - 1));
    this.store.setSerialPageSize(event.recordPerPage);
    this.fetchSerials();
  }

  /** Xuất theo MỌI điều kiện đang áp dụng, gồm cả nhánh kho (§4.2). */
  export(): void {
    this.service.export(this.currentCriteria()).subscribe({
      next: (response) => saveBlobResponse(response, STOCK_INVENTORY_EXPORT_FILE),
    });
  }

  private currentCriteria(): StockInventoryCriteria {
    return { ...this.criteria, warehouseId: this.store.getSelectedWarehouse()?.data ?? null };
  }

  private fetchList(): void {
    const seq = ++this.listSeq;
    this.service.search(this.currentCriteria(), this.store.getCurrentPage() + 1, this.store.getPageSize()).subscribe({
      next: (res) => {
        if (seq !== this.listSeq) {
          return;
        }
        const rows = res?.content ?? [];
        this.store.setList(rows, res?.totalElements ?? 0);
        this.selectFirstRow(rows);
      },
      error: () => {
        if (seq !== this.listSeq) {
          return;
        }
        this.store.setList([], 0);
        this.selectFirstRow([]);
      },
    });
  }

  /** BR11: mỗi lần vẽ lại luôn chọn dòng đầu; trang rỗng thì bỏ chọn và đóng vùng F. */
  private selectFirstRow(rows: StockInventory[]): void {
    if (!rows.length) {
      this.store.setSelectedRow(null);
      this.store.setSerialPanelOpen(false);
      return;
    }
    this.selectRow(rows[0]);
  }

  private fetchSerials(): void {
    const row = this.store.getSelectedRow();
    if (!row) {
      return;
    }
    const seq = ++this.serialSeq;
    this.store.setSerials([], 0);
    this.service.serials(row.id, this.store.getSerialPage() + 1, this.store.getSerialPageSize()).subscribe({
      next: (res) => {
        if (seq === this.serialSeq) {
          this.store.setSerials(res?.content ?? [], res?.totalElements ?? 0);
        }
      },
      error: () => {
        if (seq === this.serialSeq) {
          this.store.setSerials([], 0);
        }
      },
    });
  }
}
