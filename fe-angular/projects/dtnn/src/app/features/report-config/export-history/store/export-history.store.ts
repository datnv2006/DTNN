import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { REPORT_DEFAULT_PAGE_SIZE } from '../../shared/constants/report-shared.const';
import { EXPORT_HISTORY_DEFAULT_SORT } from '../constants/export-history.const';
import { ReportExportHistory } from '../dto/export-history.dto';

@Injectable()
export class ExportHistoryStore extends StoreBase {
  private readonly list = signal<ReportExportHistory[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(REPORT_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(EXPORT_HISTORY_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(EXPORT_HISTORY_DEFAULT_SORT.sortDirection);
  /** Id job đang tải file — dùng để khóa tạm đúng nút của dòng đó. */
  private readonly downloadingId = signal<number | null>(null);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getDownloadingId = computed(() => this.downloadingId());

  setList(list: ReportExportHistory[], totalRecords: number): void {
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

  setDownloadingId(id: number | null): void {
    this.downloadingId.set(id);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(REPORT_DEFAULT_PAGE_SIZE);
    this.sortField.set(EXPORT_HISTORY_DEFAULT_SORT.sortField);
    this.sortDirection.set(EXPORT_HISTORY_DEFAULT_SORT.sortDirection);
    this.downloadingId.set(null);
  }
}
