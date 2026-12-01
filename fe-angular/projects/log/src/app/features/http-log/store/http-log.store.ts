import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { HTTP_LOG_DEFAULT_PAGE_SIZE, HTTP_LOG_DEFAULT_SORT } from '../constants/http-log.const';
import type { HttpLog } from '../dto/http-log.dto';

/** Chỉ signal, KHÔNG inject service (Rule §3). Provide ở ROUTE nên state huỷ khi rời màn. */
@Injectable()
export class HttpLogStore extends StoreBase {
  private readonly list = signal<HttpLog[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(HTTP_LOG_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(HTTP_LOG_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(HTTP_LOG_DEFAULT_SORT.sortDirection);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());

  setList(list: HttpLog[], totalRecords: number): void {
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
    this.currentPage.set(0);
    this.pageSize.set(HTTP_LOG_DEFAULT_PAGE_SIZE);
    this.sortField.set(HTTP_LOG_DEFAULT_SORT.sortField);
    this.sortDirection.set(HTTP_LOG_DEFAULT_SORT.sortDirection);
  }
}
