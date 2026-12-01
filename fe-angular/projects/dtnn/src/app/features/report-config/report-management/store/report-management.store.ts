import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { REPORT_DEFAULT_PAGE_SIZE } from '../../shared/constants/report-shared.const';
import { SelectOption } from '../../shared/dto/report-shared.dto';
import { REPORT_CONFIG_DEFAULT_SORT } from '../constants/report-management.const';
import { ReportConfig } from '../dto/report-config.dto';

@Injectable()
export class ReportManagementStore extends StoreBase {
  private readonly list = signal<ReportConfig[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(REPORT_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(REPORT_CONFIG_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(REPORT_CONFIG_DEFAULT_SORT.sortDirection);

  /** Dropdown dùng ở cả ô lọc và dialog — nạp 1 lần khi vào màn. */
  private readonly groupOptions = signal<SelectOption[]>([]);
  private readonly connectionOptions = signal<SelectOption[]>([]);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getGroupOptions = computed(() => this.groupOptions());
  getConnectionOptions = computed(() => this.connectionOptions());

  setList(list: ReportConfig[], totalRecords: number): void {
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

  setGroupOptions(options: SelectOption[]): void {
    this.groupOptions.set(options);
  }

  setConnectionOptions(options: SelectOption[]): void {
    this.connectionOptions.set(options);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(REPORT_DEFAULT_PAGE_SIZE);
    this.sortField.set(REPORT_CONFIG_DEFAULT_SORT.sortField);
    this.sortDirection.set(REPORT_CONFIG_DEFAULT_SORT.sortDirection);
    this.groupOptions.set([]);
    this.connectionOptions.set([]);
  }
}
