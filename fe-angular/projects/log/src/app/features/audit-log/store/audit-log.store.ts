import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { AUDIT_LOG_DEFAULT_PAGE_SIZE, AUDIT_LOG_DEFAULT_SORT } from '../constants/audit-log.const';
import type { AuditClientApp } from '../../audit-client-app/dto/audit-client-app.dto';
import type { AuditLog } from '../dto/audit-log.dto';

/**
 * Chỉ signal, KHÔNG inject service (Rule §3). Provide ở ROUTE nên state bị huỷ khi rời màn.
 */
@Injectable()
export class AuditLogStore extends StoreBase {
  private readonly list = signal<AuditLog[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  /** Danh mục app (kể cả ngừng dùng) — cho dropdown lọc + tra tên app ở lưới/popup. */
  private readonly apps = signal<AuditClientApp[]>([]);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(AUDIT_LOG_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(AUDIT_LOG_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(AUDIT_LOG_DEFAULT_SORT.sortDirection);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getApps = computed(() => this.apps());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());

  setList(list: AuditLog[], totalRecords: number): void {
    this.list.set(list);
    this.totalRecords.set(totalRecords);
  }

  setLoading(loading: boolean): void {
    this.loading.set(loading);
  }

  setApps(apps: AuditClientApp[]): void {
    this.apps.set(apps);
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
    this.apps.set([]);
    this.currentPage.set(0);
    this.pageSize.set(AUDIT_LOG_DEFAULT_PAGE_SIZE);
    this.sortField.set(AUDIT_LOG_DEFAULT_SORT.sortField);
    this.sortDirection.set(AUDIT_LOG_DEFAULT_SORT.sortDirection);
  }
}
