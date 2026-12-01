import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '../../../core/base/store';
import { USERS_DEFAULT_PAGE_SIZE, USERS_DEFAULT_SORT } from '../constants/users-management.const';
import type { KeycloakUser } from '../dto/users-management.dto';

@Injectable()
export class UsersManagementStore extends StoreBase {
  private readonly list = signal<KeycloakUser[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(1);
  private readonly pageSize = signal(USERS_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(USERS_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(USERS_DEFAULT_SORT.sortDirection);

  readonly getList = computed(() => this.list());
  readonly getTotalRecords = computed(() => this.totalRecords());
  readonly getLoading = computed(() => this.loading());
  readonly getCurrentPage = computed(() => this.currentPage());
  readonly getPageSize = computed(() => this.pageSize());
  readonly getSortField = computed(() => this.sortField());
  readonly getSortDirection = computed(() => this.sortDirection());

  setList(list: KeycloakUser[], totalRecords: number): void {
    this.list.set(list);
    this.totalRecords.set(totalRecords);
  }

  setLoading(value: boolean): void {
    this.loading.set(value);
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
    this.currentPage.set(1);
    this.pageSize.set(USERS_DEFAULT_PAGE_SIZE);
    this.sortField.set(USERS_DEFAULT_SORT.sortField);
    this.sortDirection.set(USERS_DEFAULT_SORT.sortDirection);
  }
}
