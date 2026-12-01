import { Injectable, signal } from '@angular/core';
import {
  PERMISSION_CONFIG_DEFAULT_PAGE_SIZE,
  PERMISSION_RULE_DEFAULT_SORT,
  PERMISSION_STATUS_OPTIONS,
} from '../constants/permission-config.const';
import type { PermissionRule, PermissionStatus } from '../dto/permission-rule.dto';

/**
 * Store quản lý state của Rule list
 */
@Injectable()
export class PermissionRuleStore {
  private readonly list = signal<PermissionRule[]>([]);
  private readonly totalRecords = signal<number>(0);
  private readonly loading = signal<boolean>(false);
  private readonly currentPage = signal<number>(0);
  private readonly pageSize = signal<number>(PERMISSION_CONFIG_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(PERMISSION_RULE_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(PERMISSION_RULE_DEFAULT_SORT.sortDirection);
  private readonly statusOptions = signal<{ label: string; value: PermissionStatus }[]>(PERMISSION_STATUS_OPTIONS);

  // Getters
  readonly getList = this.list.asReadonly();
  readonly getTotalRecords = this.totalRecords.asReadonly();
  readonly getLoading = this.loading.asReadonly();
  readonly getCurrentPage = this.currentPage.asReadonly();
  readonly getPageSize = this.pageSize.asReadonly();
  readonly getSortField = this.sortField.asReadonly();
  readonly getSortDirection = this.sortDirection.asReadonly();
  readonly getStatusOptions = this.statusOptions.asReadonly();

  // Setters
  setList(list: PermissionRule[], total: number): void {
    this.list.set(list);
    this.totalRecords.set(total);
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

  setStatusOptions(options: { label: string; value: PermissionStatus }[]): void {
    this.statusOptions.set(options);
  }

  reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(PERMISSION_CONFIG_DEFAULT_PAGE_SIZE);
    this.sortField.set(PERMISSION_RULE_DEFAULT_SORT.sortField);
    this.sortDirection.set(PERMISSION_RULE_DEFAULT_SORT.sortDirection);
    this.statusOptions.set(PERMISSION_STATUS_OPTIONS);
  }
}
