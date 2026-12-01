import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { GOODS_COMPONENT_DEFAULT_PAGE_SIZE, GoodsComponentType } from '../constants/goods-component.const';
import { GoodsComponent, GoodsComponentSelection, GoodsComponentTreeNode } from '../dto/goods-component.dto';

@Injectable()
export class GoodsComponentStore extends StoreBase {
  private readonly activeType = signal<GoodsComponentType>('ACCESSORY');
  private readonly tree = signal<GoodsComponentTreeNode[]>([]);
  private readonly selection = signal<GoodsComponentSelection | null>(null);
  private readonly list = signal<GoodsComponent[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(GOODS_COMPONENT_DEFAULT_PAGE_SIZE);
  private readonly statusOptions = signal<{ label: string; value: number }[]>([]);

  getActiveType = computed(() => this.activeType());
  getTree = computed(() => this.tree());
  getSelection = computed(() => this.selection());
  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getStatusOptions = computed(() => this.statusOptions());

  setActiveType(type: GoodsComponentType): void {
    this.activeType.set(type);
  }

  setTree(nodes: GoodsComponentTreeNode[]): void {
    this.tree.set(nodes);
  }

  setSelection(selection: GoodsComponentSelection | null): void {
    this.selection.set(selection);
  }

  setList(list: GoodsComponent[], totalRecords: number): void {
    this.list.set(list);
    this.totalRecords.set(totalRecords);
  }

  setLoading(loading: boolean): void {
    this.loading.set(loading);
  }

  setCurrentPage(page: number): void {
    this.currentPage.set(page);
  }

  setStatusOptions(options: { label: string; value: number }[]): void {
    this.statusOptions.set(options);
  }

  setPageSize(size: number): void {
    this.pageSize.set(size);
  }

  override reset(): void {
    this.activeType.set('ACCESSORY');
    this.tree.set([]);
    this.selection.set(null);
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(GOODS_COMPONENT_DEFAULT_PAGE_SIZE);
    this.statusOptions.set([]);
  }
}
