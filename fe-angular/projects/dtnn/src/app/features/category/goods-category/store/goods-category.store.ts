import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import {
  DEFAULT_MINISTRY_OPTIONS,
  GOODS_CATEGORY_DEFAULT_PAGE_SIZE,
  GOODS_CATEGORY_DEFAULT_SORT,
} from '../constants/goods-category.const';
import { GoodsCategoryDto } from '../dto/goods-category.dto';

@Injectable()
export class GoodsCategoryStore extends StoreBase {
  private readonly list = signal<GoodsCategoryDto[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(1);
  private readonly pageSize = signal(GOODS_CATEGORY_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(GOODS_CATEGORY_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(GOODS_CATEGORY_DEFAULT_SORT.sortDirection);
  private readonly ministryOptions = signal<{ label: string; value: string }[]>(DEFAULT_MINISTRY_OPTIONS);
  private readonly goodsClassOptions = signal<{ label: string; value: string }[]>([]);
  /** Dropdown Mục đích — nạp từ `AP_DOMAIN` TYPE=`PURPOSE`. */
  private readonly purposeOptions = signal<{ label: string; value: string }[]>([]);
  /** Dropdown Trạng thái — nạp từ `AP_DOMAIN` TYPE=`CATSTATUS`, không hardcode. */
  private readonly statusOptions = signal<{ label: string; value: number }[]>([]);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getMinistryOptions = computed(() => this.ministryOptions());
  getGoodsClassOptions = computed(() => this.goodsClassOptions());
  getPurposeOptions = computed(() => this.purposeOptions());
  getStatusOptions = computed(() => this.statusOptions());

  setList(list: GoodsCategoryDto[], totalRecords: number): void {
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
  setMinistryOptions(options: { label: string; value: string }[]): void {
    this.ministryOptions.set(options);
  }
  setGoodsClassOptions(options: { label: string; value: string }[]): void {
    this.goodsClassOptions.set(options);
  }
  setPurposeOptions(options: { label: string; value: string }[]): void {
    this.purposeOptions.set(options);
  }
  setStatusOptions(options: { label: string; value: number }[]): void {
    this.statusOptions.set(options);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(1);
    this.pageSize.set(GOODS_CATEGORY_DEFAULT_PAGE_SIZE);
    this.sortField.set(GOODS_CATEGORY_DEFAULT_SORT.sortField);
    this.sortDirection.set(GOODS_CATEGORY_DEFAULT_SORT.sortDirection);
    this.ministryOptions.set([]);
    this.goodsClassOptions.set([]);
    this.purposeOptions.set([]);
    this.statusOptions.set([]);
  }
}
