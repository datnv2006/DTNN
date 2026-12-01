import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { RegulationType } from '../dto/regulation-type.dto';
import { REGULATION_TYPE_DEFAULT_PAGE_SIZE, REGULATION_TYPE_DEFAULT_SORT } from '../constants/regulation-type.const';

@Injectable()
export class RegulationTypeStore extends StoreBase {
  private readonly list = signal<RegulationType[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(REGULATION_TYPE_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(REGULATION_TYPE_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(REGULATION_TYPE_DEFAULT_SORT.sortDirection);
  private readonly statusOptions = signal<{ label: string; value: number }[]>([]);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getStatusOptions = computed(() => this.statusOptions());

  setList(list: RegulationType[], totalRecords: number): void {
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
    this.pageSize.set(REGULATION_TYPE_DEFAULT_PAGE_SIZE);
    this.sortField.set(REGULATION_TYPE_DEFAULT_SORT.sortField);
    this.sortDirection.set(REGULATION_TYPE_DEFAULT_SORT.sortDirection);
    this.statusOptions.set([]);
  }
}
