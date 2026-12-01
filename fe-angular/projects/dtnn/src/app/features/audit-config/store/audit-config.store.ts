import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { AUDIT_CONFIG_DEFAULT_PAGE_SIZE, AUDIT_CONFIG_DEFAULT_SORT } from '../constants/audit-config.const';
import type { AuditConfig } from '../dto/audit-config.dto';

/** Chỉ signal, KHÔNG inject service (Rule §3). Provide ở ROUTE nên state bị huỷ khi rời màn.
 * @param list Danh sách bản ghi.
 * @param totalRecords Tổng số bản ghi.
 * @param loading Loading.
 * @param currentPage Số trang hiện tại (1-based, khớp quy ước của `cdtnn-paginator`).
 * @param pageSize Số lượng bản ghi trên một trang.
 * @param sortField Trường sắp xếp.
 * @param sortDirection Hướng sắp xếp.
 */
@Injectable()
export class AuditConfigStore extends StoreBase {
  private readonly list = signal<AuditConfig[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(1);
  private readonly pageSize = signal(AUDIT_CONFIG_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(AUDIT_CONFIG_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(AUDIT_CONFIG_DEFAULT_SORT.sortDirection);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());

  setList(list: AuditConfig[], totalRecords: number): void {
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

  /** Cập nhật 1 row trong list (dùng khi toggle/update riêng lẻ để tránh fetch lại toàn bộ). */
  updateRow(updatedRow: AuditConfig): void {
    this.list.update((current) =>
      current.map((row) => (row.id === updatedRow.id ? updatedRow : row))
    );
  }

  /** Set loading riêng cho 1 row (dùng khi toggle/update riêng lẻ). */
  setRowLoading(rowId: number, loading: boolean): void {
    this.list.update((current) =>
      current.map((row) => (row.id === rowId ? { ...row, _loading: loading } : row))
    );
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(1);
    this.pageSize.set(AUDIT_CONFIG_DEFAULT_PAGE_SIZE);
    this.sortField.set(AUDIT_CONFIG_DEFAULT_SORT.sortField);
    this.sortDirection.set(AUDIT_CONFIG_DEFAULT_SORT.sortDirection);
  }
}
