import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { GOODS_ATTRIBUTE_DEFAULT_PAGE_SIZE, GOODS_ATTRIBUTE_DEFAULT_SORT } from '../constants/goods-attribute.const';
import { GoodsAttribute } from '../dto/goods-attribute.dto';

@Injectable()
export class GoodsAttributeStore extends StoreBase {
  private readonly list = signal<GoodsAttribute[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  // 1-BASED. Thanh phan trang cua core (`custom-cdtnn-paginator`) to do trang dang chon bang
  // `effectiveCurrentPage() === page` voi page chay tu 1; de 0 thi khong nut nao sang.
  // Backend cung nhan 1-based: `page > 0 ? page - 1 : 0` (GoodsAttributeServiceImpl:419).
  private readonly currentPage = signal(1);
  private readonly pageSize = signal(GOODS_ATTRIBUTE_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(GOODS_ATTRIBUTE_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(GOODS_ATTRIBUTE_DEFAULT_SORT.sortDirection);

  readonly getList = computed(() => this.list());
  readonly getTotalRecords = computed(() => this.totalRecords());
  readonly getLoading = computed(() => this.loading());
  readonly getCurrentPage = computed(() => this.currentPage());
  readonly getPageSize = computed(() => this.pageSize());
  readonly getSortField = computed(() => this.sortField());
  readonly getSortDirection = computed(() => this.sortDirection());

  setList(list: GoodsAttribute[], totalRecords: number): void {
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

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(1);
    this.pageSize.set(GOODS_ATTRIBUTE_DEFAULT_PAGE_SIZE);
    this.sortField.set(GOODS_ATTRIBUTE_DEFAULT_SORT.sortField);
    this.sortDirection.set(GOODS_ATTRIBUTE_DEFAULT_SORT.sortDirection);
  }
}
