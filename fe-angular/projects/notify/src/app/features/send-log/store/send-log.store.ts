import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { SEND_LOG_DEFAULT_PAGE_SIZE, SEND_LOG_DEFAULT_SORT } from '../constants/send-log.const';
import type { NotifySendLog } from '../dto/send-log.dto';

/** Chỉ signal, KHÔNG inject service (Rule §3). Provide ở ROUTE nên state huỷ khi rời màn. */
@Injectable()
export class SendLogStore extends StoreBase {
  private readonly list = signal<NotifySendLog[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(SEND_LOG_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(SEND_LOG_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(SEND_LOG_DEFAULT_SORT.sortDirection);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());

  setList(list: NotifySendLog[], totalRecords: number): void {
    this.list.set(list);
    this.totalRecords.set(totalRecords);
  }

  setLoading(value: boolean): void {
    this.loading.set(value);
  }

  setCurrentPage(value: number): void {
    this.currentPage.set(value);
  }

  setPageSize(value: number): void {
    this.pageSize.set(value);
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
    this.pageSize.set(SEND_LOG_DEFAULT_PAGE_SIZE);
    this.sortField.set(SEND_LOG_DEFAULT_SORT.sortField);
    this.sortDirection.set(SEND_LOG_DEFAULT_SORT.sortDirection);
  }
}
