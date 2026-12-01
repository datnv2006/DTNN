import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { PreservationCriteria } from '../dto/preservation-criteria.dto';
import { PRESERVATION_CRITERIA_DEFAULT_PAGE_SIZE, PRESERVATION_CRITERIA_DEFAULT_SORT } from '../constants/preservation-criteria.const';

@Injectable()
export class PreservationCriteriaStore extends StoreBase {
  private readonly list = signal<PreservationCriteria[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(PRESERVATION_CRITERIA_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(PRESERVATION_CRITERIA_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(PRESERVATION_CRITERIA_DEFAULT_SORT.sortDirection);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());

  setList(list: PreservationCriteria[], totalRecords: number): void {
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
    this.pageSize.set(PRESERVATION_CRITERIA_DEFAULT_PAGE_SIZE);
    this.sortField.set(PRESERVATION_CRITERIA_DEFAULT_SORT.sortField);
    this.sortDirection.set(PRESERVATION_CRITERIA_DEFAULT_SORT.sortDirection);
  }
}
