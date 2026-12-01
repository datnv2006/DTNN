import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { REPORT_DEFAULT_PAGE_SIZE } from '../../shared/constants/report-shared.const';
import { REPORT_GROUP_DEFAULT_SORT } from '../constants/report-group.const';
import { ReportGroup } from '../dto/report-group.dto';

@Injectable()
export class ReportGroupStore extends StoreBase {
  private readonly list = signal<ReportGroup[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(REPORT_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(REPORT_GROUP_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(REPORT_GROUP_DEFAULT_SORT.sortDirection);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());

  setList(list: ReportGroup[], totalRecords: number): void {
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
    this.pageSize.set(REPORT_DEFAULT_PAGE_SIZE);
    this.sortField.set(REPORT_GROUP_DEFAULT_SORT.sortField);
    this.sortDirection.set(REPORT_GROUP_DEFAULT_SORT.sortDirection);
  }
}
