import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { MENU_ITEM_DEFAULT_PAGE_SIZE, MENU_ITEM_DEFAULT_SORT } from '../constants/menu-item.const';
import type { MenuItem, MenuItemSummary } from '../dto/menu-item.dto';

@Injectable()
export class MenuItemStore extends StoreBase {
  private readonly list = signal<MenuItem[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(MENU_ITEM_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(MENU_ITEM_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(MENU_ITEM_DEFAULT_SORT.sortDirection);
  private readonly rootGroups = signal<MenuItem[]>([]);
  private readonly summary = signal<MenuItemSummary | null>(null);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getRootGroups = computed(() => this.rootGroups());
  getSummary = computed(() => this.summary());

  setList(list: MenuItem[], totalRecords: number): void {
    this.list.set(list);
    this.totalRecords.set(totalRecords);
  }

  setLoading(loading: boolean): void {
    this.loading.set(loading);
  }

  setCurrentPage(page: number): void {
    this.currentPage.set(page);
  }

  setPageSize(size: number): void {
    this.pageSize.set(size);
  }

  setSort(field: string, direction: string): void {
    this.sortField.set(field);
    this.sortDirection.set(direction);
  }

  setRootGroups(groups: MenuItem[]): void {
    this.rootGroups.set(groups);
  }

  setSummary(summary: MenuItemSummary | null): void {
    this.summary.set(summary);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(MENU_ITEM_DEFAULT_PAGE_SIZE);
    this.sortField.set(MENU_ITEM_DEFAULT_SORT.sortField);
    this.sortDirection.set(MENU_ITEM_DEFAULT_SORT.sortDirection);
    this.rootGroups.set([]);
    this.summary.set(null);
  }
}
