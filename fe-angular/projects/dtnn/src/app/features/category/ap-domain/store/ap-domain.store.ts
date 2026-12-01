import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { ApDomain } from '../dto/ap-domain.dto';
import { AP_DOMAIN_DEFAULT_PAGE_SIZE, AP_DOMAIN_DEFAULT_SORT } from '../constants/ap-domain.const';

@Injectable()
export class ApDomainStore extends StoreBase {
  private readonly list = signal<ApDomain[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(AP_DOMAIN_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(AP_DOMAIN_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(AP_DOMAIN_DEFAULT_SORT.sortDirection);
  private readonly statusOptions = signal<{ label: string; value: number }[]>([]);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getStatusOptions = computed(() => this.statusOptions());

  setList(list: ApDomain[], totalRecords: number): void {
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

  setStatusOptions(options: { label: string; value: number }[]): void {
    this.statusOptions.set(options);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(AP_DOMAIN_DEFAULT_PAGE_SIZE);
    this.sortField.set(AP_DOMAIN_DEFAULT_SORT.sortField);
    this.sortDirection.set(AP_DOMAIN_DEFAULT_SORT.sortDirection);
    this.statusOptions.set([]);
  }
}
