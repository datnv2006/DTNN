import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { WfDraft, WfDraftStatus } from '../dto/process-list.dto';
import { WF_DRAFT_DEFAULT_PAGE_SIZE, WF_DRAFT_DEFAULT_SORT } from '../constants/process-list.const';

@Injectable()
export class ProcessListStore extends StoreBase {
  private readonly list = signal<WfDraft[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(WF_DRAFT_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(WF_DRAFT_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(WF_DRAFT_DEFAULT_SORT.sortDirection);
  /** Chỉ giữ MÃ — nhãn dịch ở facade theo ngôn ngữ hiện hành. */
  private readonly statusCodes = signal<WfDraftStatus[]>([]);
  /** processKey của dòng đang chọn — chỉ để tô nền, click dòng KHÔNG mở designer. */
  private readonly selectedKey = signal<string | undefined>(undefined);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getStatusCodes = computed(() => this.statusCodes());
  getSelectedKey = computed(() => this.selectedKey());

  setList(list: WfDraft[], totalRecords: number): void {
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

  setStatusCodes(codes: WfDraftStatus[]): void {
    this.statusCodes.set(codes);
  }

  setSelectedKey(key: string | undefined): void {
    this.selectedKey.set(key);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(WF_DRAFT_DEFAULT_PAGE_SIZE);
    this.sortField.set(WF_DRAFT_DEFAULT_SORT.sortField);
    this.sortDirection.set(WF_DRAFT_DEFAULT_SORT.sortDirection);
    this.statusCodes.set([]);
    this.selectedKey.set(undefined);
  }
}
