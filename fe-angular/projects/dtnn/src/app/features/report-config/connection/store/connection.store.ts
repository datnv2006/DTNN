import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { REPORT_DEFAULT_PAGE_SIZE } from '../../shared/constants/report-shared.const';
import { CONNECTION_DEFAULT_SORT } from '../constants/connection.const';
import { ReportConnection } from '../dto/connection.dto';

/** CHỈ signal + computed + setter. Không gọi HTTP, không inject service khác (Rule §3). */
@Injectable()
export class ConnectionStore extends StoreBase {
  private readonly list = signal<ReportConnection[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(REPORT_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(CONNECTION_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(CONNECTION_DEFAULT_SORT.sortDirection);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());

  setList(list: ReportConnection[], totalRecords: number): void {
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
    this.sortField.set(CONNECTION_DEFAULT_SORT.sortField);
    this.sortDirection.set(CONNECTION_DEFAULT_SORT.sortDirection);
  }
}
