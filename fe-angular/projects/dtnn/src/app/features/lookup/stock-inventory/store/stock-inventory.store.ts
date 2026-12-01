import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import type { TreeNode } from 'primeng/api';
import { STOCK_INVENTORY_DEFAULT_PAGE_SIZE } from '../constants/stock-inventory.const';
import type { StockInventory, StockInventorySerial } from '../dto/stock-inventory.dto';

@Injectable()
export class StockInventoryStore extends StoreBase {
  private readonly list = signal<StockInventory[]>([]);
  private readonly totalRecords = signal(0);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(STOCK_INVENTORY_DEFAULT_PAGE_SIZE);
  private readonly selectedRow = signal<StockInventory | null>(null);
  private readonly warehouseTree = signal<TreeNode<number>[]>([]);
  private readonly selectedWarehouse = signal<TreeNode<number> | null>(null);
  private readonly goodsTree = signal<TreeNode<number | null>[]>([]);
  private readonly serialPanelOpen = signal(false);
  private readonly serials = signal<StockInventorySerial[]>([]);
  private readonly serialTotal = signal(0);
  private readonly serialPage = signal(0);
  private readonly serialPageSize = signal(STOCK_INVENTORY_DEFAULT_PAGE_SIZE);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSelectedRow = computed(() => this.selectedRow());
  getWarehouseTree = computed(() => this.warehouseTree());
  getSelectedWarehouse = computed(() => this.selectedWarehouse());
  getGoodsTree = computed(() => this.goodsTree());
  getSerialPanelOpen = computed(() => this.serialPanelOpen());
  getSerials = computed(() => this.serials());
  getSerialTotal = computed(() => this.serialTotal());
  getSerialPage = computed(() => this.serialPage());
  getSerialPageSize = computed(() => this.serialPageSize());

  setList(list: StockInventory[], totalRecords: number): void {
    this.list.set(list);
    this.totalRecords.set(totalRecords);
  }

  setCurrentPage(page: number): void {
    this.currentPage.set(page);
  }

  setPageSize(size: number): void {
    this.pageSize.set(size);
  }

  setSelectedRow(row: StockInventory | null): void {
    this.selectedRow.set(row);
  }

  setWarehouseTree(tree: TreeNode<number>[]): void {
    this.warehouseTree.set(tree);
  }

  setSelectedWarehouse(node: TreeNode<number> | null): void {
    this.selectedWarehouse.set(node);
  }

  setGoodsTree(tree: TreeNode<number | null>[]): void {
    this.goodsTree.set(tree);
  }

  setSerialPanelOpen(open: boolean): void {
    this.serialPanelOpen.set(open);
  }

  setSerials(serials: StockInventorySerial[], total: number): void {
    this.serials.set(serials);
    this.serialTotal.set(total);
  }

  setSerialPage(page: number): void {
    this.serialPage.set(page);
  }

  setSerialPageSize(size: number): void {
    this.serialPageSize.set(size);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.currentPage.set(0);
    this.pageSize.set(STOCK_INVENTORY_DEFAULT_PAGE_SIZE);
    this.selectedRow.set(null);
    this.warehouseTree.set([]);
    this.selectedWarehouse.set(null);
    this.goodsTree.set([]);
    this.serialPanelOpen.set(false);
    this.serials.set([]);
    this.serialTotal.set(0);
    this.serialPage.set(0);
    this.serialPageSize.set(STOCK_INVENTORY_DEFAULT_PAGE_SIZE);
  }
}
