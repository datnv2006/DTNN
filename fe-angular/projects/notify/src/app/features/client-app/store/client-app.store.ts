import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { CLIENT_APP_DEFAULT_SORT } from '../constants/client-app.const';
import type { ApDomainOption, NtfClientApp } from '../dto/client-app.dto';

const DEFAULT_PAGE_SIZE = 10;

/** Chỉ signal, KHÔNG inject service (Rule §3). Provide ở ROUTE nên state huỷ khi rời màn. */
@Injectable()
export class ClientAppStore extends StoreBase {
  private readonly list = signal<NtfClientApp[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(CLIENT_APP_DEFAULT_SORT.field);
  private readonly sortDirection = signal<string>(CLIENT_APP_DEFAULT_SORT.direction);
  private readonly modules = signal<ApDomainOption[]>([]);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getModules = computed(() => this.modules());

  setList(list: NtfClientApp[], totalRecords: number): void {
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

  setModules(value: ApDomainOption[]): void {
    this.modules.set(value);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(DEFAULT_PAGE_SIZE);
    this.sortField.set(CLIENT_APP_DEFAULT_SORT.field);
    this.sortDirection.set(CLIENT_APP_DEFAULT_SORT.direction);
  }
}
