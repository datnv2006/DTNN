import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { ENDPOINT_CONFIG_DEFAULT_PAGE_SIZE, ENDPOINT_CONFIG_DEFAULT_SORT } from '../constants/endpoint-config.const';
import type { EndpointConfig, EndpointSummary } from '../dto/endpoint-config.dto';

@Injectable()
export class EndpointConfigStore extends StoreBase {
  private readonly list = signal<EndpointConfig[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly summary = signal<EndpointSummary | null>(null);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(ENDPOINT_CONFIG_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(ENDPOINT_CONFIG_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(ENDPOINT_CONFIG_DEFAULT_SORT.sortDirection);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getSummary = computed(() => this.summary());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());

  setList(list: EndpointConfig[], totalRecords: number): void {
    this.list.set(list);
    this.totalRecords.set(totalRecords);
  }

  setSummary(summary: EndpointSummary | null): void {
    this.summary.set(summary);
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
    this.summary.set(null);
    this.currentPage.set(0);
    this.pageSize.set(ENDPOINT_CONFIG_DEFAULT_PAGE_SIZE);
    this.sortField.set(ENDPOINT_CONFIG_DEFAULT_SORT.sortField);
    this.sortDirection.set(ENDPOINT_CONFIG_DEFAULT_SORT.sortDirection);
  }
}
