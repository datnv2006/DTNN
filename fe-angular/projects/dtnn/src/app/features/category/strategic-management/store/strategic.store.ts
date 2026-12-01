import { computed, Injectable, signal } from "@angular/core";
import { StoreBase } from "../../../../core/base/store";
import { Strategic } from "../dto/strategic.dto";
import { STRATEGIC_DEFAULT_PAGE_SIZE, STRATEGIC_DEFAULT_SORT } from "../constants/strategic.const";

@Injectable()
export class StrategicStore extends StoreBase {
  private readonly list = signal<Strategic[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(1);
  private readonly pageSize = signal(STRATEGIC_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(STRATEGIC_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(STRATEGIC_DEFAULT_SORT.sortDirection);
  private readonly statusOptions = signal<{ label: string; value: number }[]>([]);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getStatusOptions = computed(() => this.statusOptions());

  setList(list: Strategic[], totalRecords: number): void {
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

  setStatusOptions(options: { label: string; value: number }[]): void {
    this.statusOptions.set(options);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(1);
    this.pageSize.set(STRATEGIC_DEFAULT_PAGE_SIZE);
    this.sortField.set(STRATEGIC_DEFAULT_SORT.sortField);
    this.sortDirection.set(STRATEGIC_DEFAULT_SORT.sortDirection);
    this.statusOptions.set([]);
  }
}