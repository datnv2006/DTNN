import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { DOC_FIELD_KEY_DEFAULT_PAGE_SIZE, DOC_FIELD_KEY_DEFAULT_SORT } from '../constants/doc-field-key.const';
import type { DocFieldKeyDto, DocFieldKeySummary } from '../dto/doc-field-key.dto';

@Injectable()
export class DocFieldKeyStore extends StoreBase {
  private readonly list = signal<DocFieldKeyDto[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(DOC_FIELD_KEY_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(DOC_FIELD_KEY_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(DOC_FIELD_KEY_DEFAULT_SORT.sortDirection);
  private readonly summary = signal<DocFieldKeySummary | null>(null);
  private readonly linkTypeOptions = signal<{ label: string; value: string }[]>([]);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getSummary = computed(() => this.summary());
  getLinkTypeOptions = computed(() => this.linkTypeOptions());

  setList(list: DocFieldKeyDto[], totalRecords: number): void {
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

  setSummary(summary: DocFieldKeySummary | null): void {
    this.summary.set(summary);
  }

  setLinkTypeOptions(options: { label: string; value: string }[]): void {
    this.linkTypeOptions.set(options);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(DOC_FIELD_KEY_DEFAULT_PAGE_SIZE);
    this.sortField.set(DOC_FIELD_KEY_DEFAULT_SORT.sortField);
    this.sortDirection.set(DOC_FIELD_KEY_DEFAULT_SORT.sortDirection);
    this.summary.set(null);
    this.linkTypeOptions.set([]);
  }
}
